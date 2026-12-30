package com.fenglin.cloud.gateway;

import com.fenglin.cloud.common.security.JwtClaims;
import com.fenglin.cloud.common.security.JwtService;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 统一认证入口：校验 JWT，覆盖（而非信任）客户端传入的 X-FL-* 头。
 * 管理端实例额外强制 client_id=fl-admin 与 PLATFORM_ADMIN 角色。
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private final JwtService jwtService;
    private final ServiceTokenService serviceTokenService;
    private final String mode;

    public JwtAuthFilter(JwtService jwtService, ServiceTokenService serviceTokenService,
                         @Value("${fl.gateway.mode:user}") String mode) {
        this.jwtService = jwtService;
        this.serviceTokenService = serviceTokenService;
        this.mode = mode;
    }

    /** 管理端可登录角色：三员 + 历史平台管理员。 */
    private static final java.util.Set<String> ADMIN_ROLES = java.util.Set.of(
            "PLATFORM_ADMIN", "SYSTEM_ADMIN", "SECURITY_ADMIN", "SECURITY_AUDITOR");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        // 必须在剥离伪造头之前读取：平台管理员可指定本次请求的租户上下文。
        String requestedActiveTenant =
                exchange.getRequest().getHeaders().getFirst("X-FL-Active-Tenant");
        ServerHttpRequest.Builder builder = exchange.getRequest().mutate().headers(this::stripSpoofed);
        ServerWebExchange sanitized = exchange.mutate().request(builder.build()).build();

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequest().getMethod().name())
                || path.startsWith("/actuator")
                || path.equals("/api/auth/login")
                || path.equals("/api/auth/activate")
                || path.equals("/api/auth/password/change")
                || path.equals("/api/auth/mfa/verify")
                || path.equals("/api/auth/mfa/enroll")
                || path.equals("/api/auth/mfa/activate")
                // 连接器开放入站：实例 HMAC 签名 + nonce 防重放，不使用用户 JWT
                || path.startsWith("/api/open/")
                // 支付渠道异步回调：由渠道签名验签，不能用用户 JWT 拦截
                || path.startsWith("/api/billing/payments/callback/")) {
            return chain.filter(sanitized);
        }

        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return reject(sanitized, HttpStatus.UNAUTHORIZED, "FL100401", "缺少 Bearer Token");
        }

        JwtClaims claims;
        try {
            claims = jwtService.parse(authorization.substring(7));
        } catch (Exception ex) {
            return reject(sanitized, HttpStatus.UNAUTHORIZED, "FL100401", "Token 无效或已过期");
        }

        if ("admin".equals(mode)) {
            if (!"fl-admin".equals(claims.clientId())) {
                return reject(sanitized, HttpStatus.FORBIDDEN, "FL100403", "管理端仅接受管理端登录凭证");
            }
            if (path.startsWith("/api/admin/") && claims.roles().stream().noneMatch(ADMIN_ROLES::contains)) {
                return reject(sanitized, HttpStatus.FORBIDDEN, "FL100403", "需要平台管理员角色");
            }
        } else if (path.startsWith("/api/admin/")) {
            return reject(sanitized, HttpStatus.FORBIDDEN, "FL100403", "管理端接口不在用户端网关暴露");
        }

        String requestId = exchange.getRequest().getHeaders().getFirst("X-FL-Request-Id");
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }

        // 平台管理员在管理端可通过 X-FL-Active-Tenant 指定本次请求的租户上下文
        // （连接器控制台等平台级页面没有租户归属）。仅 PLATFORM_ADMIN 生效，
        // 其余角色一律忽略该头，仍使用令牌内的租户。
        String activeTenant = requestedActiveTenant;
        String tenantHeader = claims.tenantId() == null ? "" : claims.tenantId();
        if ("admin".equals(mode) && activeTenant != null
                && claims.roles().contains("PLATFORM_ADMIN")
                && activeTenant.matches("^tnt_[A-Za-z0-9_-]{2,64}$")) {
            tenantHeader = activeTenant;
        }

        ServerHttpRequest request = sanitized.getRequest().mutate()
                .headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION))
                .header("X-FL-Request-Id", requestId)
                .header("X-FL-User", claims.userId())
                .header("X-FL-User-Name", encode(claims.userName()))
                .header("X-FL-Tenant", tenantHeader)
                .header("X-FL-Roles", String.join(",", claims.roles()))
                .header("X-FL-Perms", String.join(",", claims.permissions()))
                .header("X-FL-Client", claims.clientId() == null ? "" : claims.clientId())
                .header("X-FL-Token-Version", Integer.toString(claims.tokenVersion()))
                .headers(headers -> {
                    String serviceToken = serviceTokenService.tokenOrNull();
                    if (serviceToken != null) {
                        headers.set(ServiceTokenService.HEADER, serviceToken);
                    }
                })
                .build();

        exchange.getResponse().getHeaders().add("X-FL-Request-Id", requestId);
        return chain.filter(sanitized.mutate().request(request).build());
    }

    private void stripSpoofed(HttpHeaders headers) {
        List<String> names = new ArrayList<>(headers.keySet());
        names.stream()
                .filter(name -> name.toLowerCase().startsWith("x-fl-"))
                .forEach(headers::remove);
    }

    private static String encode(String value) {
        if (value == null) {
            return "";
        }
        return "b64:" + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static Mono<Void> reject(ServerWebExchange exchange, HttpStatus status,
                                     String code, String message) {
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
        return -100;
    }
}
