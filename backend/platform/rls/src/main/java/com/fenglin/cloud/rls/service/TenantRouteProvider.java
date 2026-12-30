package com.fenglin.cloud.rls.service;

import com.fenglin.cloud.rls.dto.TenantRoute;

/**
 * 路由解析入口。数据面实现通常为「本地缓存 → Redis → fl-mid-tenant
 * {@code GET /api/internal/tenant/route}」，本接口只约束最终结果。
 */
@FunctionalInterface
public interface TenantRouteProvider {

    /**
     * 查询租户的数据库路由信息。
     *
     * @return 租户路由；返回 null 表示控制面确认无路由（调用方必须 fail-closed）
     */
    TenantRoute resolve(String tenantId);
}
