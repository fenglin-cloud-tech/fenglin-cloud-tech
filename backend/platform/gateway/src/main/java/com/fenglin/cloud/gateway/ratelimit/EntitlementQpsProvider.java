package com.fenglin.cloud.gateway.ratelimit;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import com.fenglin.cloud.gateway.service.EntitlementCache;

/**
 * 从权益快照读取套餐 QPS（quota.apiQps）；无快照/未配置时返回空，过滤器回退默认容量。
 */
@Component
public class EntitlementQpsProvider implements TenantQpsProvider {

    private final EntitlementCache cache;

    public EntitlementQpsProvider(EntitlementCache cache) {
        this.cache = cache;
    }

    @Override
    public Mono<Integer> limit(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return Mono.empty();
        }
        return cache.load(tenantId)
                .map(entry -> parse(entry.quotas().get("apiQps")))
                .filter(value -> value > 0);
    }

    private static int parse(String value) {
        try {
            return value == null ? 0 : Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
