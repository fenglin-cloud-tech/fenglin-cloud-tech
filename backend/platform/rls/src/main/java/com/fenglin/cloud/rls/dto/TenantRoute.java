package com.fenglin.cloud.rls.dto;

import com.fenglin.cloud.rls.service.SecretResolver;

/**
 * 租户数据面路由（控制面 {@code tenant_db_route} 的数据面快照）。
 *
 * <p>只携带路由决策，不携带 DSN 明文；L2 通过 {@code dsnSecretRef} 交给
 * {@link SecretResolver} 解析。字段与 isolation-license 契约的 {@code DbRoute} 对齐。</p>
 */
public record TenantRoute(String routeId, String tenantId, int level, String clusterCode,
                          String databaseName, String schemaName, int shardKey,
                          String dsnSecretRef, int maxPoolSize, String status, int version) {

    public static final int LEVEL_L0 = 0;
    public static final int LEVEL_L1 = 1;
    public static final int LEVEL_L2 = 2;
    public static final int LEVEL_L3 = 3;

    public boolean isSharedSchema() {
        return level == LEVEL_L1 && schemaName != null && !schemaName.isBlank();
    }

    public boolean isDedicated() {
        return level == LEVEL_L2 || level == LEVEL_L3;
    }

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
