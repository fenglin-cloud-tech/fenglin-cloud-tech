package com.fenglin.cloud.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 网关权益拦截：必需单元缺失 403 FL110602；权益不可用 fail-closed 503 FL120701；
 * 通过时注入 X-FL-Units；旧快照标记 stale。
 */
class EntitlementFilterTest {

    private final EntitlementCache cache = mock(EntitlementCache.class);
    private final AtomicReference<org.springframework.web.server.ServerWebExchange> downstream =
            new AtomicReference<>();
    private final GatewayFilterChain chain = exchange -> {
        downstream.set(exchange);
        return Mono.empty();
    };

    @Test
    void coveredUnitsPassAndInjectHeaders() {
        EntitlementFilter filter = filter();
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P0-1", "P2-01"), false)));

        MockServerWebExchange exchange = exchange("/api/mom/bom");
        filter.filter(exchange, chain).block();

        assertNotNull(downstream.get());
        assertEquals("P0-1,P2-01",
                downstream.get().getRequest().getHeaders().getFirst("X-FL-Units"));
        assertEquals("9",
                downstream.get().getRequest().getHeaders().getFirst("X-FL-Entitlement-Version"));
        assertNull(downstream.get().getRequest().getHeaders().getFirst("X-FL-Entitlement-Stale"));
    }

    @Test
    void missingUnitIsForbidden() {
        EntitlementFilter filter = filter();
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P0-1"), false)));

        MockServerWebExchange exchange = exchange("/api/mom/bom");
        filter.filter(exchange, chain).block();

        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
        assertNull(downstream.get());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains("FL110602"));
    }

    @Test
    void entitlementUnavailableFailsClosed() {
        EntitlementFilter filter = filter();
        when(cache.load("tnt_demo")).thenReturn(Mono.empty());

        MockServerWebExchange exchange = exchange("/api/mom/bom");
        filter.filter(exchange, chain).block();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains("FL120701"));
    }

    @Test
    void staleSnapshotIsMarked() {
        EntitlementFilter filter = filter();
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P2-01", "P2-02"), true)));

        MockServerWebExchange exchange = exchange("/api/mom/bom");
        filter.filter(exchange, chain).block();

        assertNotNull(downstream.get());
        assertEquals("true",
                downstream.get().getRequest().getHeaders().getFirst("X-FL-Entitlement-Stale"));
    }

    @Test
    void billingAndAuthPathsAreExempt() {
        EntitlementFilter filter = filter();
        filter.filter(exchange("/api/billing/subscription"), chain).block();
        assertNotNull(downstream.get());
    }

    private EntitlementFilter filter() {
        EntitlementProperties properties = new EntitlementProperties();
        properties.setEnabled(true);
        properties.setRoutes(Map.of("/api/mom/", "P2-01", "/api/expense/", "P0-1"));
        return new EntitlementFilter(properties, cache);
    }

    private static MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path)
                .header("X-FL-Tenant", "tnt_demo")
                .header("X-FL-Client", "fl-work")
                .build());
    }

    private static EntitlementCache.CacheEntry entry(List<String> units, boolean stale) {
        return new EntitlementCache.CacheEntry(units, 9, Instant.now(), stale);
    }
}
