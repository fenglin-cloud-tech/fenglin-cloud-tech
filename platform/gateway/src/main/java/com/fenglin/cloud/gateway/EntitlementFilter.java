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
import java.util.UUID;

/**
 * 网关权益校验（拦截点 3）：路径前缀 → 必需单元；未覆盖返回 403 FL110602，
 * 权益服务不可用且无 5 分钟内快照返回 503 FL120701（fail-closed），
 * 通过后向下游注入 X-FL-Units / X-FL-Entitlement-Version。
 */
@Component
public class EntitlementFilter implements GlobalFilter, Ordered {

    private final EntitlementProperties properties;
    private final EntitlementCache cache;

    public EntitlementFilter(EntitlementProperties properties, EntitlementCache cache) {
        this.properties = properties;
        this.cache = cache;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!properties.isEnabled()) {
            return chain.filter(exchange);
        }
        String path = exchange.getRequest().getURI().getPath();
        if (isExempt(path) || "OPTIONS".equalsIgnoreCase(exchange.getRequest().getMethod().name())) {
            return chain.filter(exchange);
        }
        String tenantId = exchange.getRequest().getHeaders().getFirst("X-FL-Tenant");
        String clientId = exchange.getRequest().getHeaders().getFirst("X-FL-Client");
        if (tenantId == null || tenantId.isBlank() || "fl-admin".equals(clientId)) {
            return chain.filter(exchange);
        }
        List<String> required = properties.requiredUnits(path);
        if (required.isEmpty()) {
            return chain.filter(exchange);
        }
        return cache.load(tenantId)
                .map(java.util.Optional::of)
                .defaultIfEmpty(java.util.Optional.empty())
                .flatMap(optional -> {
                    if (optional.isEmpty()) {
                        return reject(exchange, HttpStatus.SERVICE_UNAVAILABLE, "FL120701",
                                "权益服务不可用，请稍后重试");
                    }
                    EntitlementCache.CacheEntry entry = optional.get();
                    List<String> missing = required.stream()
                            .filter(unit -> !entry.units().contains(unit)).toList();
                    if (!missing.isEmpty()) {
                        return reject(exchange, HttpStatus.FORBIDDEN, "FL110602",
                                "订阅未包含所需单元：" + String.join(",", missing));
                    }
                    ServerHttpRequest request = exchange.getRequest().mutate()
                            .header("X-FL-Units", String.join(",", entry.units()))
                            .header("X-FL-Entitlement-Version", Integer.toString(entry.version()))
                            .headers(headers -> {
                                if (entry.stale()) {
                                    headers.set("X-FL-Entitlement-Stale", "true");
                                }
                            })
                            .build();
                    return chain.filter(exchange.mutate().request(request).build());
                });
    }

    private static boolean isExempt(String path) {
        return path.startsWith("/actuator")
                || path.startsWith("/api/auth/")
                || path.startsWith("/api/billing/")
                || path.startsWith("/api/tenants/current")
                || path.startsWith("/api/internal/");
    }

    private static Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String code,
                                     String message) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"code":"%s","message":"%s","requestId":"%s","data":null}
                """.formatted(code, message, UUID.randomUUID());
        DataBuffer buffer = exchange.getResponse().bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -90;
    }
}
