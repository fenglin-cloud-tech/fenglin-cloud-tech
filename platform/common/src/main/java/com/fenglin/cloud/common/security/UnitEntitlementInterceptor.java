package com.fenglin.cloud.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.common.tenant.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 单元权益拦截：读取网关注入的 {@code X-FL-Units}，按 {@link RequireUnit} 判断是否放行。
 * 返回 403 + FL110602，与设计 04 §3.2「单元/功能未订阅」一致。
 */
public class UnitEntitlementInterceptor implements HandlerInterceptor {

    public static final String UNITS_HEADER = "X-FL-Units";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequireUnit required = method.getMethodAnnotation(RequireUnit.class);
        if (required == null) {
            required = method.getBeanType().getAnnotation(RequireUnit.class);
        }
        if (required == null) {
            return true;
        }
        String header = request.getHeader(UNITS_HEADER);
        if (header == null) {
            // 网关未注入（本地直连或尚未升级网关）时不做单元拦截，避免破坏既有调用。
            return true;
        }
        Set<String> entitled = new LinkedHashSet<>();
        Arrays.stream(header.split(",")).map(String::trim)
                .filter(item -> !item.isEmpty()).forEach(entitled::add);
        List<String> requiredUnits = List.of(required.value());
        boolean allowed = required.any()
                ? requiredUnits.stream().anyMatch(entitled::contains)
                : entitled.containsAll(requiredUnits);
        if (allowed) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        MAPPER.writeValue(response.getWriter(), Map.of(
                "code", "FL110602",
                "message", "单元或功能未订阅：" + String.join(",", requiredUnits),
                "requestId", TenantContext.requestId(),
                "data", Map.of("requiredUnits", requiredUnits,
                        "entitledUnits", List.copyOf(entitled))));
        return false;
    }
}
