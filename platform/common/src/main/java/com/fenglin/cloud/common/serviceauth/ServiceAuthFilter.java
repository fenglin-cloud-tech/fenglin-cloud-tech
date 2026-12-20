package com.fenglin.cloud.common.serviceauth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 内部接口服务凭据校验：{@code /internal/**}、{@code /api/internal/**} 必须携带有效服务令牌。
 *
 * <p>与既有"受信头"叠加而非替代：受信头决定身份（哪个租户/操作人），
 * 服务令牌证明调用方确实是集群内服务，二者缺一不可。开启后直接访问服务端口
 * 伪造 {@code X-FL-*} 头会因缺少服务令牌被拒绝。</p>
 */
public class ServiceAuthFilter extends OncePerRequestFilter {

    private final ServiceTokenService tokenService;

    public ServiceAuthFilter(ServiceTokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!tokenService.enabled()) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return !(path.startsWith("/internal/") || path.startsWith("/api/internal/")
                || path.contains("/internal/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String token = request.getHeader(ServiceTokenService.HEADER);
        try {
            String caller = tokenService.verify(token);
            request.setAttribute("fl.service.caller", caller);
            chain.doFilter(request, response);
        } catch (ServiceTokenService.ServiceAuthException ex) {
            reject(response, ex.getMessage());
        }
    }

    private static void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("""
                {"code":"FL100401","message":"内部接口需有效服务凭据：%s","requestId":null,"data":null}
                """.formatted(message));
    }
}
