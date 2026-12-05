package com.fenglin.auth.web.dto;

import com.fenglin.auth.entity.PlatformOperatorEntity;

import java.time.Instant;

/**
 * OPEN-06 二期 P2-2：平台运维名单视图。
 */
public record PlatformOperatorView(
        long userId,
        long homeTenantId,
        String status,
        Instant effectiveAt,
        Instant expireAt,
        Long appointmentId,
        Long grantedBy,
        Instant revokedAt,
        Long revokedBy,
        String revokeReason,
        boolean active) {

    public static PlatformOperatorView of(PlatformOperatorEntity entity, Instant now) {
        boolean active = "ACTIVE".equals(entity.getStatus())
                && entity.getRevokedAt() == null
                && (entity.getEffectiveAt() == null || !entity.getEffectiveAt().isAfter(now))
                && (entity.getExpireAt() == null || entity.getExpireAt().isAfter(now));
        return new PlatformOperatorView(
                entity.getUserId(),
                entity.getHomeTenantId(),
                entity.getStatus(),
                entity.getEffectiveAt(),
                entity.getExpireAt(),
                entity.getAppointmentId(),
                entity.getGrantedBy(),
                entity.getRevokedAt(),
                entity.getRevokedBy(),
                entity.getRevokeReason(),
                active);
    }
}
