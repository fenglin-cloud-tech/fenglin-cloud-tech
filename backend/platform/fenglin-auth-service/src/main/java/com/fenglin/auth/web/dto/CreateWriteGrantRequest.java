package com.fenglin.auth.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.Map;

/**
 * OPEN-06 二期 2.1：申请跨租户写工单。
 */
public record CreateWriteGrantRequest(
        @NotNull Long targetTenantId,
        @NotBlank String actionCode,
        @NotBlank String ticketNo,
        @NotBlank String reason,
        Instant effectiveFrom,
        Instant effectiveTo,
        Integer maxUses,
        Map<String, Object> targetFilter) {
}
