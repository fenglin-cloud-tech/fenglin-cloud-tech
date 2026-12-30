package com.fenglin.cloud.common.security;

import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 端点访问策略守卫：把 RBAC 从「默认放行」改为「默认拒绝」。
 *
 * <p>判定顺序：
 * <ol>
 *   <li>{@link PublicEndpoint}：放行（登录、支付回调等，凭据由网关或渠道签名保证）；</li>
 *   <li>{@link InternalEndpoint}：放行，但要求 {@code ServiceAuthFilter} 已写入调用方标识
 *       （服务间认证开启时），否则 401；</li>
 *   <li>{@link RequirePermission}：交给 {@link PermissionInterceptor} 做权限点判定；</li>
 *   <li>{@link AuthenticatedEndpoint}：要求存在已认证操作人，否则 401；</li>
 *   <li>以上皆无：拒绝（403 {@code FL100403}），并在日志中给出控制器与方法名，
 *       使「新增端点忘记声明策略」在联调阶段立刻暴露，而不是形成长期的鉴权盲区。</li>
 * </ol>
 *
 * <p>该拦截器排在 {@link PermissionInterceptor} 之前，只做策略归属判定，不做权限点比对。
 */
public class EndpointAccessInterceptor implements HandlerInterceptor {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Logger log = LoggerFactory.getLogger(EndpointAccessInterceptor.class);

    /** ServiceAuthFilter 写入的服务调用方标识。 */
    static final String SERVICE_CALLER_ATTRIBUTE = "fl.service.caller";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        if (has(method, PublicEndpoint.class)) {
            return true;
        }
        if (has(method, InternalEndpoint.class)) {
            Object caller = request.getAttribute(SERVICE_CALLER_ATTRIBUTE);
            if (caller != null || TenantContext.isPlatformOperator()) {
                return true;
            }
            reject(response, "内部端点仅允许服务间调用，请携带有效服务令牌");
            return false;
        }
        if (has(method, RequirePermission.class)) {
            return true;
        }
        if (has(method, AuthenticatedEndpoint.class)) {
            if (TenantContext.userId() != null) {
                return true;
            }
            reject(response, "该端点要求已认证用户");
            return false;
        }
        log.warn("端点未声明访问策略，按默认拒绝处理：{}#{}", method.getBeanType().getSimpleName(),
                method.getMethod().getName());
        reject(response, "端点未声明访问策略（@RequirePermission/@InternalEndpoint/@PublicEndpoint），默认拒绝");
        return false;
    }

    private static boolean has(HandlerMethod method, Class<? extends java.lang.annotation.Annotation> type) {
        return method.getMethodAnnotation(type) != null
                || method.getBeanType().getAnnotation(type) != null;
    }

    private static void reject(HttpServletResponse response, String message) throws java.io.IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        MAPPER.writeValue(response.getWriter(), Map.of(
                "code", "FL100403",
                "message", message,
                "requestId", TenantContext.requestId(),
                "data", Map.of()));
    }
}
