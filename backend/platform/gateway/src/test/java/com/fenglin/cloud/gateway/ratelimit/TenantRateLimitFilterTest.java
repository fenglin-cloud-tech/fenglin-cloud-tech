package com.fenglin.cloud.gateway.ratelimit;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantRateLimitFilterTest {

    @Test
    void limitsPerTenantAndReturnsRetryAfter() {
        TenantRateLimiter limiter = new TenantRateLimiter(1, 0.01);
        TenantRateLimitFilter filter = new TenantRateLimitFilter(limiter);
        AtomicInteger passed = new AtomicInteger();

        MockServerWebExchange first = exchange("tnt_demo");
        filter.filter(first, chain(passed)).block();
        assertEquals(200, first.getResponse().getStatusCode() == null
                ? 200 : first.getResponse().getStatusCode().value());

        MockServerWebExchange second = exchange("tnt_demo");
        filter.filter(second, chain(passed)).block();

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, second.getResponse().getStatusCode());
        assertNotNull(second.getResponse().getHeaders().getFirst("Retry-After"));
        assertTrue(Long.parseLong(second.getResponse().getHeaders().getFirst("Retry-After")) >= 1);

        // 其他租户不受影响
        MockServerWebExchange otherTenant = exchange("tnt_second");
        filter.filter(otherTenant, chain(passed)).block();
        assertTrue(otherTenant.getResponse().getStatusCode() == null
                || otherTenant.getResponse().getStatusCode().value() < 400);
        assertEquals(2, passed.get());
    }

    @Test
    void planQpsFromEntitlementOverridesDefaultCapacity() {
        // 默认容量 100，但套餐 apiQps=2 → 按套餐限流
        TenantRateLimiter limiter = new TenantRateLimiter(100, 100);
        TenantRateLimitFilter filter = new TenantRateLimitFilter(limiter,
                tenantId -> Mono.just("tnt_demo".equals(tenantId) ? 2 : 0));
        AtomicInteger passed = new AtomicInteger();

        for (int i = 0; i < 2; i++) {
            MockServerWebExchange exchange = exchange("tnt_demo");
            filter.filter(exchange, chain(passed)).block();
            assertTrue(exchange.getResponse().getStatusCode() == null
                    || exchange.getResponse().getStatusCode().value() < 400);
        }
        MockServerWebExchange third = exchange("tnt_demo");
        filter.filter(third, chain(passed)).block();
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, third.getResponse().getStatusCode());
        assertEquals(2, passed.get());

        // 未返回套餐 QPS 的租户仍用默认容量
        MockServerWebExchange fallback = exchange("tnt_other");
        filter.filter(fallback, chain(passed)).block();
        assertTrue(fallback.getResponse().getStatusCode() == null
                || fallback.getResponse().getStatusCode().value() < 400);
    }

    @Test
    void refillsOverTime() throws InterruptedException {
        TenantRateLimiter limiter = new TenantRateLimiter(1, 100);
        assertTrue(limiter.tryAcquire("tenant:tnt_demo").allowed());
        assertFalse(limiter.tryAcquire("tenant:tnt_demo").allowed());
        Thread.sleep(30);
        assertTrue(limiter.tryAcquire("tenant:tnt_demo").allowed());
    }

    private static MockServerWebExchange exchange(String tenantId) {
        return MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/expense/reports")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-User", "u_zhangsan")
                .build());
    }

    private static GatewayFilterChain chain(AtomicInteger passed) {
        return exchange -> {
            passed.incrementAndGet();
            return Mono.empty();
        };
    }
}
