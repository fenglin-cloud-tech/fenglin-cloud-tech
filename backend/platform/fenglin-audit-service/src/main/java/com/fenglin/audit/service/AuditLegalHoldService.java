package com.fenglin.audit.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.audit.mapper.AuditRetentionMapper;
import com.fenglin.audit.web.dto.LegalHoldRequest;
import com.fenglin.audit.web.dto.LegalHoldView;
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
 * 审计 legal hold：独立表，tenant_id=-1 表示平台范围。
 * 只要存在 ACTIVE 且覆盖目标月份的 hold，整月分区一律不退役。
 */
@Service
public class AuditLegalHoldService {

    private final AuditRetentionMapper mapper;

    public AuditLegalHoldService(AuditRetentionMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<LegalHoldView> list(String status) {
        String normalized = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (normalized != null && !"ACTIVE".equals(normalized) && !"RELEASED".equals(normalized)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "status 仅支持 ACTIVE/RELEASED");
        }
        return mapper.findHolds(normalized).stream().map(this::toView).toList();
    }

    @Transactional
    public LegalHoldView create(LegalHoldRequest request, Long operatorId) {
        long tenantId = request.tenantId() == null ? -1L : request.tenantId();
        if (tenantId == 0 || tenantId < -1) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "tenant_id 必须是 -1 或正整数");
        }
        String caseNo = requireText(request.caseNo(), "case_no", 64);
        String reason = requireText(request.reason(), "reason", 512);
        String fromMonth = requireMonth(request.fromMonth(), "from_month");
        String toMonth = requireMonth(request.toMonth(), "to_month");
        if (fromMonth.compareTo(toMonth) > 0) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "from_month 不能晚于 to_month");
        }
        long id = IdWorker.getId();
        mapper.insertHold(id, tenantId, caseNo, reason, fromMonth, toMonth, operatorId);
        return toView(mapper.findHold(id));
    }

    @Transactional
    public LegalHoldView release(long id, Long operatorId, String reason) {
        Map<String, Object> current = mapper.findHold(id);
        if (current == null) {
            throw new BizException(CommonErrorCode.NOT_FOUND, "legal hold 不存在: " + id);
        }
        if (!"ACTIVE".equals(current.get("status"))) {
            throw new BizException(CommonErrorCode.CONFLICT, "legal hold 已解除: " + id);
        }
        mapper.releaseHold(id, operatorId, reason == null || reason.isBlank() ? null : reason.trim());
        return toView(mapper.findHold(id));
    }

    @Transactional(readOnly = true)
    public long countActiveCovering(String partitionKey) {
        return mapper.countActiveHoldCoveringMonth(partitionKey);
    }

    private String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, field + " 不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, field + " 长度不能超过 " + maxLength);
        }
        return trimmed;
    }

    private String requireMonth(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (!trimmed.matches("\\d{6}")) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, field + " 必须是 yyyyMM 格式");
        }
        return trimmed;
    }

    private LegalHoldView toView(Map<String, Object> row) {
        return new LegalHoldView(
                ((Number) row.get("id")).longValue(),
                ((Number) row.get("tenant_id")).longValue(),
                (String) row.get("case_no"),
                (String) row.get("reason"),
                (String) row.get("from_month"),
                (String) row.get("to_month"),
                (String) row.get("status"),
                longOrNull(row.get("set_by")),
                toInstant(row.get("set_at")),
                longOrNull(row.get("released_by")),
                toInstant(row.get("released_at")),
                (String) row.get("release_reason"));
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
}
