package com.fenglin.audit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.audit.mapper.AuditRetentionMapper;
import com.fenglin.audit.web.dto.ChainVerifyResult;
import com.fenglin.audit.web.dto.RecordAuditRequest;
import com.fenglin.audit.web.dto.RetirementView;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.mybatis.partition.DdlConnectionConfig;
import com.fenglin.common.mybatis.partition.PartitionMaintenanceSupport;
import com.fenglin.common.mybatis.partition.PartitionSpec;
import com.fenglin.common.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 审计月分区退役状态机。
 * <p>一轮处理顺序：补齐当月/下月分区 → 清理到期退役分区（删链 + DROP）→ 对更早的月分区执行
 * 归档、链校验、DETACH。任一环节失败都不 DETACH，原分区保持在线；状态表 claim 防并发重复执行。</p>
 */
@Service
public class AuditRetirementService {

    private static final Logger log = LoggerFactory.getLogger(AuditRetirementService.class);
    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
    private static final PartitionSpec SPEC = AuditPartitionMaintainer.SPEC;
    private static final String CHAIN_TABLE = "fenglin_hub.hub_audit_chain";
    private static final long STALE_CLAIM_MINUTES = 10;

    private final AuditRetentionMapper mapper;
    private final AuditArchiveReader reader;
    private final AuditArchiveService archiveService;
    private final AuditChainService chainService;
    private final AuditRetentionPolicyService policyService;
    private final AuditLegalHoldService legalHoldService;
    private final AuditService auditService;
    private final PartitionMaintenanceSupport support;
    private final ObjectMapper objectMapper;
    private final int regretDays;

    public AuditRetirementService(AuditRetentionMapper mapper,
                                  AuditArchiveReader reader,
                                  AuditArchiveService archiveService,
                                  AuditChainService chainService,
                                  AuditRetentionPolicyService policyService,
                                  AuditLegalHoldService legalHoldService,
                                  AuditService auditService,
                                  Environment environment,
                                  ObjectMapper objectMapper,
                                  @Value("${fenglin.audit.retention.regret-days:7}") int regretDays) {
        this.mapper = mapper;
        this.reader = reader;
        this.archiveService = archiveService;
        this.chainService = chainService;
        this.policyService = policyService;
        this.legalHoldService = legalHoldService;
        this.auditService = auditService;
        this.support = new PartitionMaintenanceSupport(DdlConnectionConfig.from(environment));
        this.objectMapper = objectMapper;
        this.regretDays = Math.max(regretDays, 1);
    }

    /**
     * 执行一轮退役：返回本次处理的月份数、清理数。
     */
    public RunSummary runOnce(Instant now) {
        support.ensureMonths(SPEC, now.atZone(ZoneOffset.UTC).toLocalDate(), 2);
        int purged = purgeDue(now);
        int processed = 0;
        YearMonth current = YearMonth.from(now.atZone(ZoneOffset.UTC));
        for (String key : reader.listMonthlyPartitions(SPEC.schema(), SPEC.table())) {
            YearMonth month = parseMonth(key);
            if (month == null || !month.isBefore(current)) {
                continue;
            }
            try {
                processMonth(month, null, now);
                processed++;
            } catch (RuntimeException ex) {
                log.error("审计月分区退役失败：month={}", key, ex);
            }
        }
        return new RunSummary(processed, purged);
    }

    /**
     * 手动触发单月退役（仍受保留策略与 legal hold 约束）。
     */
    public RetirementView runMonth(String partitionKey, Long operatorId) {
        YearMonth month = parseMonth(partitionKey);
        if (month == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "partition_key 必须是 yyyyMM");
        }
        processMonth(month, operatorId, Instant.now());
        return toView(mapper.findRetirement(partitionKey));
    }

    @Transactional(readOnly = true)
    public List<RetirementView> list(String status) {
        String normalized = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        return mapper.findRetirements(normalized).stream().map(this::toView).toList();
    }

    /**
     * 7 天后悔窗口内恢复：把已 DETACH 的退役分区 ATTACH 回父表。
     */
    public RetirementView restore(String partitionKey, Long operatorId) {
        YearMonth month = parseMonth(partitionKey);
        if (month == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "partition_key 必须是 yyyyMM");
        }
        Map<String, Object> retirement = mapper.findRetirement(partitionKey);
        if (retirement == null || !"RETIRED".equals(retirement.get("status"))) {
            throw new BizException(CommonErrorCode.CONFLICT, "只有 RETIRED 状态可恢复: " + partitionKey);
        }
        Instant purgeAfter = toInstant(retirement.get("purge_after"));
        if (purgeAfter != null && !Instant.now().isBefore(purgeAfter)) {
            throw new BizException(CommonErrorCode.CONFLICT, "已超过 7 天后悔窗口，不可恢复: " + partitionKey);
        }
        boolean restored;
        try {
            restored = support.restoreRetired(SPEC, month);
        } catch (RuntimeException ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR, "恢复退役分区失败: " + ex.getMessage());
        }
        if (!restored) {
            throw new BizException(CommonErrorCode.CONFLICT, "退役分区不存在或已被其他实例处理: " + partitionKey);
        }
        mapper.markRestored(partitionKey);
        record("AUDIT_PARTITION_RESTORED", partitionKey, operatorId,
                Map.of("partition_key", partitionKey));
        return toView(mapper.findRetirement(partitionKey));
    }

    private void processMonth(YearMonth month, Long operatorId, Instant now) {
        String key = month.format(SUFFIX);
        Map<String, Object> retirement = mapper.findRetirement(key);
        if (retirement == null) {
            mapper.insertCandidate(key, "hub_audit_log_" + key, periodFrom(month), periodTo(month));
            retirement = mapper.findRetirement(key);
        }
        String status = (String) retirement.get("status");
        if ("RETIRED".equals(status) || "PURGED".equals(status) || "RESTORED".equals(status)) {
            return;
        }
        if ("ARCHIVED".equals(status)) {
            detach(month, operatorId, now);
            return;
        }
        if ("ARCHIVING".equals(status)) {
            Instant updatedAt = toInstant(retirement.get("updated_at"));
            if (updatedAt != null && updatedAt.isAfter(now.minus(STALE_CLAIM_MINUTES, ChronoUnit.MINUTES))) {
                return;
            }
            mapper.releaseToCandidate(key, (String) retirement.get("max_event_class"));
        }
        if (mapper.claim(key) == 0) {
            return;
        }

        String eventClass = null;
        try {
            eventClass = reader.classify(month).maxEventClass();
            int onlineMonths = policyService.effectiveOnlineMonths(eventClass);
            YearMonth cutoff = YearMonth.from(now.atZone(ZoneOffset.UTC)).minusMonths(onlineMonths);
            if (!month.isBefore(cutoff)) {
                mapper.releaseToCandidate(key, eventClass);
                return;
            }
            long holds = legalHoldService.countActiveCovering(key);
            if (holds > 0) {
                mapper.markBlocked(key, eventClass, "存在 " + holds + " 条覆盖该月的 ACTIVE legal hold");
                return;
            }
            long defaultRows = support.countDefaultRows(SPEC, month);
            if (defaultRows > 0) {
                mapper.markBlocked(key, eventClass,
                        "默认分区仍有该月残留 " + defaultRows + " 行，整月数据不完整");
                return;
            }

            Set<Long> verifiedTenants = new HashSet<>();
            for (Long tenantId : reader.chainTenantIds(month)) {
                ChainVerifyResult result = verifyTenant(tenantId, month);
                if (ChainVerifyResult.FAIL.equals(result.status())) {
                    mapper.markBlocked(key, eventClass,
                            "租户 " + tenantId + " 哈希链校验失败：" + result.message());
                    return;
                }
                if (ChainVerifyResult.PASS.equals(result.status())) {
                    verifiedTenants.add(tenantId);
                }
            }

            int archiveYears = policyService.effectiveArchiveYears(eventClass);
            List<Long> tenants = reader.tenantIds(month);
            int archived = 0;
            for (Long tenantId : tenants) {
                archiveService.archiveTenant(month, eventClass, tenantId,
                        verifiedTenants.contains(tenantId), archiveYears, operatorId);
                archived++;
            }
            mapper.markArchived(key, eventClass, archived, 1);
            record("AUDIT_ARCHIVE_CREATED", key, operatorId,
                    Map.of("partition_key", key, "event_class", eventClass, "tenant_count", archived));
            detach(month, operatorId, now);
        } catch (RuntimeException ex) {
            log.error("归档月分区失败：month={} eventClass={}", key, eventClass, ex);
            mapper.markFailed(key, eventClass, truncate(ex.getMessage()));
        }
    }

    private void detach(YearMonth month, Long operatorId, Instant now) {
        String key = month.format(SUFFIX);
        try {
            if (!support.retireMonth(SPEC, month)) {
                mapper.noteArchivedError(key, "退役 DDL 未取得锁，下一轮重试");
                return;
            }
            Instant retireAfter = now.plus(regretDays, ChronoUnit.DAYS);
            mapper.markRetired(key, retireAfter, retireAfter, null);
            record("AUDIT_PARTITION_RETIRED", key, operatorId,
                    Map.of("partition_key", key, "retire_after", retireAfter.toString(),
                            "purge_after", retireAfter.toString()));
        } catch (RuntimeException ex) {
            log.error("DETACH 月分区失败，保持 ARCHIVED 状态：month={}", key, ex);
            mapper.noteArchivedError(key, truncate("DETACH 失败：" + ex.getMessage()));
        }
    }

    private int purgeDue(Instant now) {
        int purged = 0;
        for (String key : mapper.findPurgeDue(now)) {
            YearMonth month = parseMonth(key);
            if (month == null) {
                continue;
            }
            try {
                if (support.dropRetiredWithChain(SPEC, month, CHAIN_TABLE)) {
                    mapper.markPurged(key);
                    archiveService.markPurged(key, now);
                    purged++;
                    record("AUDIT_ARCHIVE_PURGED", key, null, Map.of("partition_key", key));
                }
            } catch (RuntimeException ex) {
                log.error("清理退役分区失败：month={}", key, ex);
                mapper.noteRetiredError(key, truncate("清理失败：" + ex.getMessage()));
            }
        }
        return purged;
    }

    private ChainVerifyResult verifyTenant(long tenantId, YearMonth month) {
        TenantContext.Snapshot previous = TenantContext.get();
        try {
            if (tenantId == TenantContext.PLATFORM_TENANT_ID) {
                TenantContext.setPlatform(previous == null ? null : previous.requestId());
            } else {
                TenantContext.set(tenantId, null, "SYSTEM", null, false);
            }
            return chainService.verify(tenantId, periodFrom(month), monthEndInclusive(month));
        } finally {
            TenantContext.restore(previous);
        }
    }

    /**
     * 仅用于平台事件记录；失败只记日志，不影响退役主流程。
     */
    private void record(String eventType, String partitionKey, Long operatorId, Map<String, Object> detail) {
        TenantContext.Snapshot previous = TenantContext.get();
        try {
            TenantContext.setPlatform(previous == null ? null : previous.requestId());
            auditService.record(new RecordAuditRequest(null, eventType, "audit", "ARCHIVE", "HIGH",
                    operatorId, null, "AUDIT_PARTITION", partitionKey, null, null, "SYSTEM", null,
                    "SUCCESS", objectMapper.valueToTree(new LinkedHashMap<>(detail)), Instant.now()), true);
        } catch (RuntimeException ex) {
            log.warn("平台审计事件写入失败：eventType={} partition={}", eventType, partitionKey, ex);
        } finally {
            TenantContext.restore(previous);
        }
    }

    private RetirementView toView(Map<String, Object> row) {
        if (row == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "退役记录不存在");
        }
        return new RetirementView(
                (String) row.get("partition_key"),
                (String) row.get("partition_name"),
                toInstant(row.get("period_from")),
                toInstant(row.get("period_to")),
                (String) row.get("max_event_class"),
                (String) row.get("status"),
                ((Number) row.get("archive_count")).intValue(),
                ((Number) row.get("archive_verified")).intValue() == 1,
                toInstant(row.get("retire_after")),
                toInstant(row.get("purge_after")),
                ((Number) row.get("attempt_count")).intValue(),
                (String) row.get("last_error"),
                (String) row.get("block_reason"),
                toInstant(row.get("updated_at")));
    }

    private YearMonth parseMonth(String key) {
        if (key == null || !key.matches("\\d{6}")) {
            return null;
        }
        return YearMonth.of(Integer.parseInt(key.substring(0, 4)), Integer.parseInt(key.substring(4)));
    }

    private Instant periodFrom(YearMonth month) {
        return month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private Instant periodTo(YearMonth month) {
        return month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private Instant monthEndInclusive(YearMonth month) {
        return periodTo(month).minus(1, ChronoUnit.MICROS);
    }

    private Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        return null;
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > 500 ? value.substring(0, 500) : value;
    }

    public record RunSummary(int processed, int purged) {
    }
}
