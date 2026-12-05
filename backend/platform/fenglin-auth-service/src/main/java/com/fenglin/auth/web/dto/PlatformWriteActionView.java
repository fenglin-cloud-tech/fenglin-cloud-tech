package com.fenglin.auth.web.dto;

import com.fenglin.auth.entity.PlatformWriteActionEntity;

/**
 * OPEN-06 二期 2.1：写动作目录视图。
 */
public record PlatformWriteActionView(
        String actionCode,
        String domain,
        String httpMethod,
        String pathPattern,
        String riskClass,
        boolean reversible,
        String rollbackActionCode,
        int maxBatch,
        boolean enabled) {

    public static PlatformWriteActionView of(PlatformWriteActionEntity entity) {
        return new PlatformWriteActionView(
                entity.getActionCode(),
                entity.getDomain(),
                entity.getHttpMethod(),
                entity.getPathPattern(),
                entity.getRiskClass(),
                entity.getReversible() != null && entity.getReversible() == 1,
                entity.getRollbackActionCode(),
                entity.getMaxBatch() == null ? 1 : entity.getMaxBatch(),
                entity.getEnabled() != null && entity.getEnabled() == 1);
    }
}
