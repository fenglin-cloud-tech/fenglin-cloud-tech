package com.fenglin.cloud.common.security;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fenglin.cloud.common.tenant.TenantContext;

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
        if (header == null || header.isBlank()) {
            // 经网关（存在 X-FL-Client）却无单元头：fail-closed，避免绕过网关直连业务域；
            // 无客户端头（本地直连/未升级网关）时不做单元拦截，保持既有调用兼容。
            if (request.getHeader("X-FL-Client") == null) {
                return true;
            }
            writeForbidden(response, List.of(required.value()), List.of(),
                    "缺少单元权益上下文，请通过网关访问");
            return false;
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
        writeForbidden(response, requiredUnits, List.copyOf(entitled),
                "单元或功能未订阅：" + String.join(",", requiredUnits));
        return false;
    }

    private static void writeForbidden(HttpServletResponse response, List<String> requiredUnits,
                                       List<String> entitledUnits, String message)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        MAPPER.writeValue(response.getWriter(), Map.of(
                "code", "FL110602",
                "message", message,
                "requestId", TenantContext.requestId() == null ? "" : TenantContext.requestId(),
                "data", Map.of("requiredUnits", requiredUnits,
                        "entitledUnits", entitledUnits)));
    }
}
