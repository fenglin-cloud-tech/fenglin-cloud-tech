package com.fenglin.cloud.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 网关单元权益：注入 X-FL-Units；路由所需单元全部未订阅时返回 403 + FL110602。
 */
class EntitlementFilterTest {

    private final EntitlementClient client = mock(EntitlementClient.class);
    private final EntitlementProperties properties = new EntitlementProperties();

    EntitlementFilterTest() {
        properties.setEnabled(true);
        properties.setRoutes(Map.of("/api/mom", List.of("P2-01", "P2-02")));
    }

    @Test
    void injectsEntitledUnitsHeader() {
        when(client.snapshot("tnt_demo")).thenReturn(Mono.just(
                new EntitlementClient.Snapshot(3, Set.of("P2-01", "P1-3"))));
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = exchange -> {
            forwarded.set(exchange);
            return Mono.empty();
        };
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/mom/orders")
                        .header("X-FL-Tenant", "tnt_demo").build());
        new EntitlementFilter(client, properties, "user").filter(exchange, chain).block();
        assertThat(forwarded.get()).isNotNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-FL-Units")
                .split(",")).containsExactlyInAnyOrder("P2-01", "P1-3");
    }

    @Test
    void rejectsWhenNoRequiredUnitSubscribed() {
        when(client.snapshot("tnt_demo")).thenReturn(Mono.just(
                new EntitlementClient.Snapshot(1, Set.of("P1-3"))));
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/mom/orders")
                        .header("X-FL-Tenant", "tnt_demo").build());
        new EntitlementFilter(client, properties, "user")
                .filter(exchange, e -> Mono.empty()).block();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("FL110602");
    }

    @Test
    void passesUnscopedRoutesAndAdminMode() {
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = exchange -> {
            forwarded.set(exchange);
            return Mono.empty();
        };
        MockServerWebExchange noTenant = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/mom/orders").build());
        new EntitlementFilter(client, properties, "user").filter(noTenant, chain).block();
        assertThat(forwarded.get()).isNotNull();

        forwarded.set(null);
        MockServerWebExchange admin = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/mom/orders")
                        .header("X-FL-Tenant", "tnt_demo").build());
        new EntitlementFilter(client, properties, "admin").filter(admin, chain).block();
        assertThat(forwarded.get()).isNotNull();
    }
}
