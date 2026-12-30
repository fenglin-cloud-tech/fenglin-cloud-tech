package com.fenglin.cloud.common.security;

import java.util.Arrays;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 细粒度权限校验：在网关完成认证之后，域内仍需二次校验（纵深防御）。
 */
public class PermissionInterceptor implements HandlerInterceptor {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequirePermission required = method.getMethodAnnotation(RequirePermission.class);
        if (required == null) {
            required = method.getBeanType().getAnnotation(RequirePermission.class);
        }
        if (required == null || TenantContext.isPlatformAdmin()) {
            return true;
        }
        boolean allowed = Arrays.stream(required.value())
                .anyMatch(TenantContext::hasPermission);
        if (allowed) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        MAPPER.writeValue(response.getWriter(), Map.of(
                "code", "FL100403",
                "message", "无权限访问该资源：" + String.join(",", required.value()),
                "requestId", TenantContext.requestId(),
                "data", Map.of()));
        return false;
    }
}
