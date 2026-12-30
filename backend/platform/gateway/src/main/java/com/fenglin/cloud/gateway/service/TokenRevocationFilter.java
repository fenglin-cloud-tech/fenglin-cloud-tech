package com.fenglin.cloud.gateway.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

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

/**
 * 令牌即时吊销：认证通过后校验账号状态与 token_version。
 *
 * <p>与 JWT 自身过期互补——停用/改密/角色变更会自增版本号，
 * 旧令牌在下一次请求即被拒绝，不再依赖 30 分钟 TTL。</p>
 */
@Component
public class TokenRevocationFilter implements GlobalFilter, Ordered {

    private final TokenStatusClient tokenStatusClient;
    private final boolean enabled;

    public TokenRevocationFilter(TokenStatusClient tokenStatusClient,
                                 @Value("${fl.gateway.token-status.enabled:true}") boolean enabled) {
        this.tokenStatusClient = tokenStatusClient;
        this.enabled = enabled;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!enabled || isOpen(path)) {
            return chain.filter(exchange);
        }
        ServerHttpRequest request = exchange.getRequest();
        String userId = request.getHeaders().getFirst("X-FL-User");
        String rawVersion = request.getHeaders().getFirst("X-FL-Token-Version");
        int tokenVersion;
        try {
            tokenVersion = rawVersion == null ? 0 : Integer.parseInt(rawVersion);
        } catch (NumberFormatException ex) {
            tokenVersion = -1;
        }
        int version = tokenVersion;
        return tokenStatusClient.isTokenActive(userId, version)
                .flatMap(active -> active ? chain.filter(exchange)
                        : reject(exchange, "FL100401", "登录态已失效，请重新登录"));
    }

    private static boolean isOpen(String path) {
        return path.startsWith("/actuator")
                || path.equals("/api/auth/login")
                || path.equals("/api/auth/activate")
                || path.equals("/api/auth/password/change")
                || path.equals("/api/auth/mfa/verify")
                || path.equals("/api/auth/mfa/enroll")
                || path.equals("/api/auth/mfa/activate");
    }

    private static Mono<Void> reject(ServerWebExchange exchange, String code, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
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
