package com.fenglin.cloud.gateway.ratelimit;

import reactor.core.publisher.Mono;

/**
 * 租户 QPS 来源：套餐配额（Billing → Tenant entitlement → Gateway 缓存）。
 */
@FunctionalInterface
public interface TenantQpsProvider {

    Mono<Integer> limit(String tenantId);

    static TenantQpsProvider none() {
        return tenantId -> Mono.empty();
    }
}
