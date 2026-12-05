package com.fenglin.auth.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * OPEN-06 二期 P2-2：平台运维任命/续期提名。
 */
public record CreateAppointmentRequest(
        String action,
        @NotNull Long subjectUserId,
        @NotNull Long homeTenantId,
        @NotBlank String reason,
        @NotNull Instant effectiveAt,
        Instant expireAt,
        String approvalPolicy) {
}
