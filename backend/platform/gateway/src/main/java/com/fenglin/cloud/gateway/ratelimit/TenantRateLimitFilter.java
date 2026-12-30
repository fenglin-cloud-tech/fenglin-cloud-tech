package com.fenglin.cloud.gateway.ratelimit;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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


/**
 * 网关按租户限流：超出配额返回 429 + Retry-After。
 * 在 JwtAuthFilter（-100）之后执行，此时受信头 X-FL-Tenant 已由网关写入。
 */
@Component
@ConditionalOnProperty(name = "fl.gateway.rate-limit.enabled", havingValue = "true")
public class TenantRateLimitFilter implements GlobalFilter, Ordered {

    private final TenantRateLimiter limiter;
    private final TenantQpsProvider qpsProvider;

    @Autowired
    public TenantRateLimitFilter(@Value("${fl.gateway.rate-limit.capacity:120}") int capacity,
                                 @Value("${fl.gateway.rate-limit.refill-per-second:20}")
                                 double refillPerSecond,
                                 TenantQpsProvider qpsProvider) {
        this(new TenantRateLimiter(capacity, refillPerSecond), qpsProvider);
    }

    TenantRateLimitFilter(TenantRateLimiter limiter) {
        this(limiter, TenantQpsProvider.none());
    }

    TenantRateLimitFilter(TenantRateLimiter limiter, TenantQpsProvider qpsProvider) {
        this.limiter = limiter;
        this.qpsProvider = qpsProvider;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod().name())
                || request.getURI().getPath().startsWith("/actuator")) {
            return chain.filter(exchange);
        }
        String tenantId = request.getHeaders().getFirst("X-FL-Tenant");
        boolean anonymous = tenantId == null || tenantId.isBlank();
        String key = anonymous ? "ip:" + clientIp(request) : "tenant:" + tenantId;
        if (anonymous) {
            return decide(exchange, chain, key, 0);
        }
        // 套餐 QPS：读取失败/未配置时 limit=0，回退默认容量
        return qpsProvider.limit(tenantId)
                .defaultIfEmpty(0)
                .flatMap(limit -> decide(exchange, chain, key, limit));
    }

    private Mono<Void> decide(ServerWebExchange exchange, GatewayFilterChain chain, String key,
                              int limit) {
        TenantRateLimiter.Decision decision = limit > 0 ? limiter.tryAcquire(key, limit)
                : limiter.tryAcquire(key);
        if (decision.allowed()) {
            return chain.filter(exchange);
        }
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        exchange.getResponse().getHeaders().set("Retry-After",
                String.valueOf(decision.retryAfterSeconds()));
        String body = """
                {"code":"FL100429","message":"请求过于频繁，请稍后重试","requestId":"%s","data":null}
                """.formatted(UUID.randomUUID());
        DataBuffer buffer = exchange.getResponse().bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private static String clientIp(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        InetSocketAddress remote = request.getRemoteAddress();
        return remote == null || remote.getAddress() == null
                ? "unknown" : remote.getAddress().getHostAddress();
    }

    @Override
    public int getOrder() {
        return -90;
    }
}
