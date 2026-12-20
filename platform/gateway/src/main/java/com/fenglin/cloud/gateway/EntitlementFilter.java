package com.fenglin.cloud.gateway;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 网关权益过滤：认证后读取租户权益快照，注入 {@code X-FL-Units}，并按路由单元组拦截。
 *
 * <p>顺序在 {@link JwtAuthFilter}（-100）之后、路由转发之前。未安装任何相关单元时返回
 * 403 + FL110602，与设计 04 §3.2 一致；租户中台不可用时放行但不注入单元头，
 * 由域内 {@code @RequireUnit} 做二次校验。</p>
 */
@Component
public class EntitlementFilter implements GlobalFilter, Ordered {

    private final EntitlementClient client;
    private final EntitlementProperties properties;
    private final String mode;

    public EntitlementFilter(EntitlementClient client, EntitlementProperties properties,
                             @org.springframework.beans.factory.annotation.Value(
                                     "${fl.gateway.mode:user}") String mode) {
        this.client = client;
        this.properties = properties;
        this.mode = mode;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!properties.isEnabled() || "admin".equals(mode) || isOpen(path)) {
            return chain.filter(exchange);
        }
        String tenantId = exchange.getRequest().getHeaders().getFirst("X-FL-Tenant");
        if (tenantId == null || tenantId.isBlank()) {
            return chain.filter(exchange);
        }
        return client.snapshot(tenantId).flatMap(snapshot -> {
            List<String> required = requiredUnits(path);
            if (!required.isEmpty() && required.stream().noneMatch(snapshot.units()::contains)) {
                return reject(exchange, required, snapshot.units());
            }
            ServerHttpRequest request = exchange.getRequest().mutate()
                    .header("X-FL-Units", String.join(",", snapshot.units()))
                    .build();
            return chain.filter(exchange.mutate().request(request).build());
        }).switchIfEmpty(chain.filter(exchange));
    }

    private List<String> requiredUnits(String path) {
        return properties.getRoutes().entrySet().stream()
                .filter(entry -> path.equals(entry.getKey())
                        || path.startsWith(entry.getKey() + "/"))
                .max(Map.Entry.comparingByKey(
                        (left, right) -> Integer.compare(left.length(), right.length())))
                .map(Map.Entry::getValue)
                .orElse(List.of());
    }

    private static boolean isOpen(String path) {
        return path.startsWith("/actuator")
                || path.equals("/api/auth/login")
                || path.equals("/api/auth/activate")
                || path.startsWith("/api/admin/")
                || path.startsWith("/api/internal/");
    }

    private static Mono<Void> reject(ServerWebExchange exchange, List<String> required,
                                     java.util.Set<String> entitled) {
        exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"code":"FL110602","message":"单元或功能未订阅：%s","requestId":"%s","data":{"requiredUnits":%s,"entitledUnits":%s}}
                """.formatted(String.join(",", required), UUID.randomUUID(),
                toJson(required), toJson(entitled));
        DataBuffer buffer = exchange.getResponse().bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private static String toJson(java.util.Collection<String> values) {
        return values.stream().map(item -> "\"" + item + "\"")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    @Override
    public int getOrder() {
        return -90;
    }
}
