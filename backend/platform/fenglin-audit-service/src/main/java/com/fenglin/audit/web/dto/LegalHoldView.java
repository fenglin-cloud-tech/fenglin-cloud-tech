package com.fenglin.audit.web.dto;

import java.time.Instant;

public record LegalHoldView(
        long id,
        long tenantId,
        String caseNo,
        String reason,
        String fromMonth,
        String toMonth,
        String status,
        Long setBy,
        Instant setAt,
        Long releasedBy,
        Instant releasedAt,
        String releaseReason) {
}
