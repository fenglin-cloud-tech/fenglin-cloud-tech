package com.fenglin.cloud.common.security;

import com.fenglin.cloud.common.api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.List;

/**
 * 单元权益拦截：业务域方法标注 {@link RequireUnit} 后，网关注入的 X-FL-Units 必须覆盖。
 * 非网关直连（无 X-FL-Client）跳过，由服务间调用方自行保证。
 */
public class UnitEntitlementInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequireUnit annotation = method.getMethodAnnotation(RequireUnit.class);
        if (annotation == null) {
            annotation = method.getBeanType().getAnnotation(RequireUnit.class);
        }
        if (annotation == null) {
            return true;
        }
        if (blank(request.getHeader("X-FL-Client"))) {
            return true;
        }
        String unitsHeader = request.getHeader("X-FL-Units");
        if (blank(unitsHeader)) {
            throw new ApiException("FL110602", "缺少单元权益上下文，请通过网关访问", HttpStatus.FORBIDDEN);
        }
        List<String> granted = Arrays.stream(unitsHeader.split(","))
                .map(String::trim).filter(item -> !item.isEmpty()).toList();
        List<String> missing = Arrays.stream(annotation.value())
                .filter(unit -> !granted.contains(unit)).toList();
        if (!missing.isEmpty()) {
            throw new ApiException("FL110602", "订阅未包含所需单元：" + String.join(",", missing),
                    HttpStatus.FORBIDDEN);
        }
        return true;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
