package com.fenglin.audit.service;

import com.fenglin.audit.mapper.AuditRetentionMapper;
import com.fenglin.audit.web.dto.ArchivedMonthView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * 退役月份归档元数据查询：供链校验与在线审计查询识别“区间含已退役月份”，
 * 避免把不完整的在线数据静默判为 PASS。
 */
@Service
public class AuditArchiveQueryService {

    private static final DateTimeFormatter PARTITION_KEY = DateTimeFormatter.ofPattern("yyyyMM")
            .withZone(ZoneOffset.UTC);

    private final AuditRetentionMapper mapper;

    public AuditArchiveQueryService(AuditRetentionMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * @param tenantId       为空表示平台视角（可看到全部租户归档）；否则只看该租户
     * @param includeDetails true 仅平台运维调用，返回 URI/校验和等完整元数据
     */
    @Transactional(readOnly = true)
    public List<ArchivedMonthView> findArchivedMonths(Instant from, Instant to, Long tenantId,
                                                      boolean includeDetails) {
        String fromKey = from == null ? "000000" : PARTITION_KEY.format(from);
        String toKey = to == null ? "999999" : PARTITION_KEY.format(to);
        return mapper.findArchivedMonths(fromKey, toKey, tenantId).stream()
                .map(row -> toView(row, includeDetails))
                .toList();
    }

    private ArchivedMonthView toView(Map<String, Object> row, boolean includeDetails) {
        boolean verified = ((Number) row.get("chain_verified")).intValue() == 1;
        if (!includeDetails) {
            return new ArchivedMonthView(
                    ((Number) row.get("tenant_id")).longValue(),
                    (String) row.get("partition_key"),
                    (String) row.get("max_event_class"),
                    ((Number) row.get("log_count")).longValue(),
                    ((Number) row.get("chain_count")).longValue(),
                    verified,
                    (String) row.get("first_chain_hash"),
                    (String) row.get("last_chain_hash"),
                    (String) row.get("retirement_status"),
                    toInstant(row.get("archived_at")),
                    null, null, null, null, null, null, null);
        }
        return new ArchivedMonthView(
                ((Number) row.get("tenant_id")).longValue(),
                (String) row.get("partition_key"),
                (String) row.get("max_event_class"),
                ((Number) row.get("log_count")).longValue(),
                ((Number) row.get("chain_count")).longValue(),
                verified,
                (String) row.get("first_chain_hash"),
                (String) row.get("last_chain_hash"),
                (String) row.get("retirement_status"),
                toInstant(row.get("archived_at")),
                toInstant(row.get("retain_until")),
                (String) row.get("worm_mode"),
                (String) row.get("archive_uri"),
                (String) row.get("manifest_uri"),
                (String) row.get("archive_sha256"),
                (String) row.get("manifest_sha256"),
                (String) row.get("object_version_id"));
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
}
