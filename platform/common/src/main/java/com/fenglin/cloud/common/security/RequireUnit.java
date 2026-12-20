package com.fenglin.cloud.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 单元权益注解（拦截点 5）：要求网关注入的 X-FL-Units 包含指定单元，
 * 缺失返回 403 FL110602。仅对经网关（X-FL-Client 存在）的请求生效。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireUnit {

    String[] value();
}
