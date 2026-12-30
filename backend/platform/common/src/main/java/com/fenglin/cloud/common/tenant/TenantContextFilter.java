package com.fenglin.cloud.common.tenant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 从网关注入的受信头恢复租户上下文，缺失身份直接拒绝（fail-closed）。
 * 网关会覆盖客户端伪造的 X-FL-* 头。
 */
public class TenantContextFilter extends OncePerRequestFilter {

    private static final Set<String> OPEN_PREFIXES = Set.of(
            "/actuator",
            "/api/auth/login",
            "/api/auth/activate",
            "/api/auth/password/change",
            "/api/auth/mfa/verify",
            "/api/auth/mfa/enroll",
            "/api/auth/mfa/activate",
            // 连接器开放入站：由实例 HMAC 签名 + nonce 保护，租户由实例自身确定
            "/api/open/",
            // 支付渠道异步回调：无用户身份，靠渠道签名验签保证真实性
            "/api/billing/payments/callback",
            // 网关调用：仅返回账号状态与令牌版本，由服务令牌保护，不需要租户身份
            "/api/internal/iam/token-status");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String requestId = header(request, "X-FL-Request-Id", UUID.randomUUID().toString());
        response.setHeader("X-FL-Request-Id", requestId);
        MDC.put("requestId", requestId);
        try {
            String path = request.getRequestURI();
            // 内部 API 由 ServiceAuthFilter 校验服务令牌，调用方可能没有用户身份；
            // 仅要求 X-FL-Tenant（服务间租户上下文），不强制 X-FL-User。
            if (path.startsWith("/api/internal/")) {
                String userId = request.getHeader("X-FL-User");
                TenantContext.set(requestId,
                        request.getHeader("X-FL-Tenant"),
                        userId == null || userId.isBlank() ? "service" : userId,
                        decodeName(request.getHeader("X-FL-User-Name")),
                        csv(request.getHeader("X-FL-Roles")),
                        csv(request.getHeader("X-FL-Perms")),
                        request.getHeader("X-FL-Client"));
                chain.doFilter(request, response);
                return;
            }
            boolean open = OPEN_PREFIXES.stream().anyMatch(path::startsWith);
            if (!open) {
                String userId = request.getHeader("X-FL-User");
                if (userId == null || userId.isBlank()) {
                    reject(response, requestId);
                    return;
                }
                TenantContext.set(requestId,
                        request.getHeader("X-FL-Tenant"),
                        userId,
                        decodeName(request.getHeader("X-FL-User-Name")),
                        csv(request.getHeader("X-FL-Roles")),
                        csv(request.getHeader("X-FL-Perms")),
                        request.getHeader("X-FL-Client"));
            } else {
                TenantContext.set(requestId, null, null, null, Set.of(), Set.of(),
                        request.getHeader("X-FL-Client"));
            }
            chain.doFilter(request, response);
        } finally {
            MDC.remove("requestId");
            TenantContext.clear();
        }
    }

    private static void reject(HttpServletResponse response, String requestId) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("""
                {"code":"FL100401","message":"缺少身份上下文，请通过网关访问","requestId":"%s","data":null}
                """.formatted(requestId));
    }

    private static String header(HttpServletRequest request, String name, String fallback) {
        String v = request.getHeader(name);
        return v == null || v.isBlank() ? fallback : v;
    }

    private static String decodeName(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.startsWith("b64:")) {
            return new String(Base64.getDecoder().decode(value.substring(4)),
                    StandardCharsets.UTF_8);
        }
        return value;
    }

    private static Set<String> csv(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
