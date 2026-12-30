package com.fenglin.cloud.gateway;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import com.fenglin.cloud.gateway.config.EntitlementProperties;
import com.fenglin.cloud.gateway.service.EntitlementCache;
import com.fenglin.cloud.gateway.service.EntitlementFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 网关单元权益（P6 合并）：注入单元与权益版本头；未覆盖 403 FL110602；
 * 无快照 fail-closed 503 FL120701；旧快照标记 stale；管理端/计费/内部路径豁免；
 * 路径映射按最长前缀匹配。
 */
class EntitlementFilterTest {

    private final EntitlementCache cache = mock(EntitlementCache.class);
    private final EntitlementProperties properties = new EntitlementProperties();
    private final AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

    private final GatewayFilterChain chain = exchange -> {
        forwarded.set(exchange);
        return Mono.empty();
    };

    EntitlementFilterTest() {
        properties.setEnabled(true);
        properties.setRoutes(Map.of(
                "/api/mom", List.of("P2-01", "P2-02"),
                "/api/expense/", List.of("P0-1")));
    }

    @Test
    void injectsUnitsAndEntitlementVersion() {
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P2-01", "P1-3"), 3, false)));
        MockServerWebExchange exchange = exchange("/api/mom/orders");
        filter("user").filter(exchange, chain).block();

        assertThat(forwarded.get()).isNotNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Units")
                .split(",")).containsExactlyInAnyOrder("P2-01", "P1-3");
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Entitlement-Version"))
                .isEqualTo("3");
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Entitlement-Stale"))
                .isNull();
    }

    @Test
    void rejectsWhenNoRequiredUnitSubscribed() {
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P1-3"), 1, false)));
        MockServerWebExchange exchange = exchange("/api/mom/orders");
        filter("user").filter(exchange, chain).block();

        assertThat(forwarded.get()).isNull();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange.getResponse().getBodyAsString().block())
                .contains("FL110602").contains("requiredUnits");
    }

    @Test
    void entitlementUnavailableFailsClosed() {
        when(cache.load("tnt_demo")).thenReturn(Mono.empty());
        MockServerWebExchange exchange = exchange("/api/mom/orders");
        filter("user").filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("FL120701");
    }

    @Test
    void staleSnapshotIsMarked() {
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P2-01", "P2-02"), 9, true)));
        MockServerWebExchange exchange = exchange("/api/mom/bom");
        filter("user").filter(exchange, chain).block();

        assertThat(forwarded.get()).isNotNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Entitlement-Stale"))
                .isEqualTo("true");
    }

    @Test
    void exemptPathsAndAdminModePassThrough() {
        filter("user").filter(exchange("/api/billing/subscription"), chain).block();
        assertThat(forwarded.get()).isNotNull();

        forwarded.set(null);
        filter("user").filter(exchange("/api/admin/tenants"), chain).block();
        assertThat(forwarded.get()).isNotNull();

        forwarded.set(null);
        filter("admin").filter(exchange("/api/mom/orders"), chain).block();
        assertThat(forwarded.get()).isNotNull();
    }

    @Test
    void missingTenantPassesWithoutInjection() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/mom/orders").build());
        filter("user").filter(exchange, chain).block();

        assertThat(forwarded.get()).isNotNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Units")).isNull();
    }

    @Test
    void routeMappingUsesLongestPrefixAndDoesNotMatchSiblingPath() {
        assertThat(properties.requiredUnits("/api/mom/orders")).containsExactly("P2-01", "P2-02");
        // 末尾「/」写法与无「/」等价
        assertThat(properties.requiredUnits("/api/expense/reports")).containsExactly("P0-1");
        // 前缀相似但不同路径不得误命中（P5 路径映射修复）
        assertThat(properties.requiredUnits("/api/momx")).isEmpty();
        assertThat(properties.requiredUnits("/api/mom")).containsExactly("P2-01", "P2-02");
    }

    @Test
    void searchPlatformPathPassesWithoutUnitGateAndInjectsAclHeaders() {
        // /api/search 未配置单元路由：作为平台能力放行，但仍下发单元与数据范围
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P0-1", "SCM-TMS-01"), 5, false)));
        MockServerWebExchange exchange = exchange("/api/search", "EMPLOYEE");
        filter("user").filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forwarded.get()).isNotNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Units"))
                .isEqualTo("P0-1,SCM-TMS-01");
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Entitlement-Version"))
                .isEqualTo("5");
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Data-Scope"))
                .isEqualTo("SELF");
    }

    @Test
    void searchPlatformPathGrantsAllScopeForTenantAdmin() {
        when(cache.load("tnt_demo")).thenReturn(Mono.just(entry(List.of("P0-1"), 2, false)));
        MockServerWebExchange exchange = exchange("/api/search", "TENANT_ADMIN");
        filter("user").filter(exchange, chain).block();

        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Data-Scope"))
                .isEqualTo("ALL");
    }

    @Test
    void searchPlatformPathToleratesMissingSnapshot() {
        // 平台能力不受控制面故障阻断；缺单元头时由 search 侧 fail-closed 返回 0 行
        when(cache.load("tnt_demo")).thenReturn(Mono.empty());
        MockServerWebExchange exchange = exchange("/api/search", "EMPLOYEE");
        filter("user").filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isNotEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(forwarded.get()).isNotNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Units")).isNull();
    }

    private EntitlementFilter filter(String mode) {
        return new EntitlementFilter(cache, properties, mode);
    }

    private static MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path)
                .header("X-FL-Tenant", "tnt_demo")
                .header("X-FL-Client", "fl-work")
                .build());
    }

    private static MockServerWebExchange exchange(String path, String role) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path)
                .header("X-FL-Tenant", "tnt_demo")
                .header("X-FL-Client", "fl-work")
                .header("X-FL-Roles", role)
                .build());
    }

    private static EntitlementCache.CacheEntry entry(List<String> units, int version,
                                                     boolean stale) {
        return new EntitlementCache.CacheEntry(units, version, Instant.now(), stale,
                Map.of());
    }
}
