package com.fenglin.cloud.gateway.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicInteger;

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

    private static org.springframework.cloud.gateway.filter.GatewayFilterChain chain(AtomicInteger passed) {
        return exchange -> {
            passed.incrementAndGet();
            return Mono.empty();
        };
    }
}
