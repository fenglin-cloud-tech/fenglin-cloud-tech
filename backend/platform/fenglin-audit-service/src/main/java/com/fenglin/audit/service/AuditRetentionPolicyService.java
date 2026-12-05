package com.fenglin.audit.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.audit.mapper.AuditRetentionMapper;
import com.fenglin.audit.web.dto.RetentionPolicyRequest;
import com.fenglin.audit.web.dto.RetentionPolicyView;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 审计保留策略：全局默认 + 租户只可延长。
 * 月分区退役按“整月最高事件类别”取所有启用策略的最大在线月数，保证所有租户都满足。
 */
@Service
public class AuditRetentionPolicyService {

    public static final String STANDARD = "STANDARD";
    public static final String SECURITY = "SECURITY";
    public static final String PLATFORM = "PLATFORM";

    private final AuditRetentionMapper mapper;

    public AuditRetentionPolicyService(AuditRetentionMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<RetentionPolicyView> list() {
        return mapper.findPolicies().stream().map(this::toView).toList();
    }

    @Transactional
    public RetentionPolicyView upsert(RetentionPolicyRequest request, Long operatorId) {
        String scope = normalizeScope(request.scope());
        String eventClass = normalizeClass(request.eventClass());
        Long tenantId = normalizeTenant(scope, request.tenantId());
        int onlineMonths = requireRange(request.onlineMonths(), 1, 120, "online_months");
        int archiveYears = requireRange(request.archiveYears(), 1, 50, "archive_years");
        validateExtension(scope, tenantId, eventClass, onlineMonths, archiveYears);

        long id = IdWorker.getId();
        mapper.upsertPolicy(id, scope, tenantId, eventClass, onlineMonths, archiveYears,
                Boolean.FALSE.equals(request.enabled()) ? 0 : 1,
                blankToNull(request.remark()), operatorId);
        return mapper.findPolicies().stream()
                .filter(row -> scope.equals(row.get("scope"))
                        && java.util.Objects.equals(tenantId, longOrNull(row.get("tenant_id")))
                        && eventClass.equals(row.get("event_class")))
                .findFirst()
                .map(this::toView)
                .orElseThrow(() -> new BizException(CommonErrorCode.INTERNAL_ERROR, "保留策略写入后读取失败"));
    }

    @Transactional
    public RetentionPolicyView update(long id, RetentionPolicyRequest request) {
        Map<String, Object> current = mapper.findPolicyById(id);
        if (current == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "保留策略不存在: " + id);
        }
        String scope = (String) current.get("scope");
        Long tenantId = longOrNull(current.get("tenant_id"));
        String eventClass = (String) current.get("event_class");
        int onlineMonths = requireRange(request.onlineMonths(), 1, 120, "online_months");
        int archiveYears = requireRange(request.archiveYears(), 1, 50, "archive_years");
        validateExtension(scope, tenantId, eventClass, onlineMonths, archiveYears);
        mapper.updatePolicy(id, onlineMonths, archiveYears,
                Boolean.FALSE.equals(request.enabled()) ? 0 : 1, blankToNull(request.remark()));
        return toView(mapper.findPolicyById(id));
    }

    /**
     * 该事件类别下所有启用策略的最大在线月数；没有任何策略时使用默认值。
     */
    @Transactional(readOnly = true)
    public int effectiveOnlineMonths(String eventClass) {
        int max = defaultOnlineMonths(eventClass);
        for (Map<String, Object> row : mapper.findEnabledPoliciesForClass(eventClass)) {
            max = Math.max(max, ((Number) row.get("online_months")).intValue());
        }
        return max;
    }

    /**
     * 归档年限同样只能延长，本期默认 5 年。
     */
    @Transactional(readOnly = true)
    public int effectiveArchiveYears(String eventClass) {
        int max = 5;
        for (Map<String, Object> row : mapper.findEnabledPoliciesForClass(eventClass)) {
            max = Math.max(max, ((Number) row.get("archive_years")).intValue());
        }
        return max;
    }

    private void validateExtension(String scope, Long tenantId, String eventClass,
                                   int onlineMonths, int archiveYears) {
        if (!"TENANT".equals(scope)) {
            return;
        }
        List<Map<String, Object>> globals = mapper.findPoliciesForClass(0L, eventClass);
        if (globals.isEmpty()) {
            throw new BizException(CommonErrorCode.CONFLICT, "缺少 " + eventClass + " 全局保留策略，无法创建租户策略");
        }
        Map<String, Object> global = globals.get(0);
        int globalOnline = ((Number) global.get("online_months")).intValue();
        int globalArchive = ((Number) global.get("archive_years")).intValue();
        if (onlineMonths < globalOnline) {
            throw new BizException(CommonErrorCode.BAD_REQUEST,
                    "租户策略只能延长在线期：online_months 不能小于全局 " + globalOnline);
        }
        if (archiveYears < globalArchive) {
            throw new BizException(CommonErrorCode.BAD_REQUEST,
                    "租户策略只能延长归档期：archive_years 不能小于全局 " + globalArchive);
        }
        if (tenantId == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "租户策略必须指定 tenant_id");
        }
    }

    private String normalizeScope(String scope) {
        String value = scope == null ? "" : scope.trim().toUpperCase();
        if (!"GLOBAL".equals(value) && !"TENANT".equals(value)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "scope 仅支持 GLOBAL/TENANT");
        }
        return value;
    }

    private Long normalizeTenant(String scope, Long tenantId) {
        if ("GLOBAL".equals(scope)) {
            if (tenantId != null) {
                throw new BizException(CommonErrorCode.BAD_REQUEST, "GLOBAL 策略不能指定 tenant_id");
            }
            return null;
        }
        if (tenantId == null || tenantId <= 0) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "TENANT 策略必须指定正整数 tenant_id");
        }
        return tenantId;
    }

    private String normalizeClass(String eventClass) {
        String value = eventClass == null ? "" : eventClass.trim().toUpperCase();
        if (!STANDARD.equals(value) && !SECURITY.equals(value) && !PLATFORM.equals(value)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "event_class 仅支持 STANDARD/SECURITY/PLATFORM");
        }
        return value;
    }

    private int requireRange(Integer value, int min, int max, String field) {
        if (value == null || value < min || value > max) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, field + " 必须在 " + min + ".." + max + " 之间");
        }
        return value;
    }

    private int defaultOnlineMonths(String eventClass) {
        return STANDARD.equals(eventClass) ? 12 : 24;
    }

    private RetentionPolicyView toView(Map<String, Object> row) {
        return new RetentionPolicyView(
                ((Number) row.get("id")).longValue(),
                (String) row.get("scope"),
                longOrNull(row.get("tenant_id")),
                (String) row.get("event_class"),
                ((Number) row.get("online_months")).intValue(),
                ((Number) row.get("archive_years")).intValue(),
                ((Number) row.get("enabled")).intValue() == 1,
                (String) row.get("remark"),
                toInstant(row.get("updated_at")));
    }

    private Long longOrNull(Object value) {
        return value == null ? null : ((Number) value).longValue();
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

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
