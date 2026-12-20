package com.fenglin.cloud.gateway;

import org.springframework.beans.factory.annotation.Value;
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
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 网关权益过滤（拦截点 3）：认证后读取租户权益快照，注入单元与版本头，并按路由单元组拦截。
 *
 * <p>P6 合并能力：P5 的最长前缀路径映射、管理端/内部路径豁免；计费的 fail-closed
 * （无快照 503 FL120701）、陈旧快照标记 {@code X-FL-Entitlement-Stale}、权益版本头
 * {@code X-FL-Entitlement-Version}。未覆盖单元返回 403 FL110602，域内 {@code @RequireUnit} 再校验。</p>
 */
@Component
public class EntitlementFilter implements GlobalFilter, Ordered {

    private final EntitlementCache cache;
    private final EntitlementProperties properties;
    private final String mode;

    public EntitlementFilter(EntitlementCache cache, EntitlementProperties properties,
                             @Value("${fl.gateway.mode:user}") String mode) {
        this.cache = cache;
        this.properties = properties;
        this.mode = mode;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!properties.isEnabled() || "admin".equals(mode)) {
            return chain.filter(exchange);
        }
        String path = exchange.getRequest().getURI().getPath();
        String method = exchange.getRequest().getMethod().name();
        if ("OPTIONS".equalsIgnoreCase(method) || isExempt(path)) {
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
                        // 无快照且已超出陈旧窗口：fail-closed，避免控制面故障时越权放行
                        return reject(exchange, HttpStatus.SERVICE_UNAVAILABLE, "FL120701",
                                "权益服务不可用，请稍后重试", null, null);
                    }
                    EntitlementCache.CacheEntry entry = optional.get();
                    // P5 语义：路由单元组任一命中即放行，细粒度由域内 @RequireUnit 校验
                    boolean covered = required.stream().anyMatch(entry.units()::contains);
                    if (!covered) {
                        return reject(exchange, HttpStatus.FORBIDDEN, "FL110602",
                                "单元或功能未订阅：" + String.join(",", required),
                                required, entry.units());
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
                || path.startsWith("/api/admin/")
                || path.startsWith("/api/internal/");
    }

    private static Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String code,
                                     String message, List<String> required,
                                     Collection<String> entitled) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String data = required == null ? "null"
                : "{\"requiredUnits\":" + toJson(required)
                + ",\"entitledUnits\":" + toJson(entitled) + "}";
        String body = """
                {"code":"%s","message":"%s","requestId":"%s","data":%s}
                """.formatted(code, message, UUID.randomUUID(), data);
        DataBuffer buffer = exchange.getResponse().bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private static String toJson(Collection<String> values) {
        if (values == null) {
            return "[]";
        }
        return values.stream().map(item -> "\"" + item + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }

    @Override
    public int getOrder() {
        return -90;
    }
}
