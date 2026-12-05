package com.fenglin.audit.web.dto;

public record LegalHoldRequest(
        Long tenantId,
        String caseNo,
        String reason,
        String fromMonth,
        String toMonth) {
}
