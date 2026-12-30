package com.fenglin.cloud.gateway;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import com.fenglin.cloud.gateway.service.ApiVersionAliasWebFilter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * URL 版本化兼容层：{@code /api/v1/**} 归一化为 {@code /api/**}，旧路径与开放接口不受影响。
 */
class ApiVersionAliasWebFilterTest {

    private final ApiVersionAliasWebFilter filter = new ApiVersionAliasWebFilter();

    @Test
    void rewritesVersionedPrefixToLegacyRoute() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/edu/students?page=1").build());
        AtomicReference<String> seen = new AtomicReference<>();
        filter.filter(exchange, capture(seen)).block();
        assertEquals("/api/edu/students", seen.get());
    }

    @Test
    void keepsLegacyAndOpenPathsUntouched() {
        AtomicReference<String> seen = new AtomicReference<>();
        filter.filter(MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/edu/students").build()), capture(seen)).block();
        assertEquals("/api/edu/students", seen.get());

        filter.filter(MockServerWebExchange.from(
                MockServerHttpRequest.get("/open/v1/edu/students").build()), capture(seen)).block();
        assertEquals("/open/v1/edu/students", seen.get());
    }

    @Test
    void normalizeOnlyMatchesApiV1Segment() {
        assertEquals("/api", ApiVersionAliasWebFilter.normalize("/api/v1"));
        assertEquals("/api/crm/leads", ApiVersionAliasWebFilter.normalize("/api/v1/crm/leads"));
        assertNull(ApiVersionAliasWebFilter.normalize("/api/edu"));
        assertNull(ApiVersionAliasWebFilter.normalize("/api/v10/edu"));
        assertNull(ApiVersionAliasWebFilter.normalize("/open/v1/edu"));
        assertNull(ApiVersionAliasWebFilter.normalize("/actuator/health"));
    }

    private WebFilterChain capture(AtomicReference<String> seen) {
        return exchange -> {
            seen.set(exchange.getRequest().getURI().getPath());
            return Mono.empty();
        };
    }

    private static void unused(ServerWebExchange exchange) {
    }
}
