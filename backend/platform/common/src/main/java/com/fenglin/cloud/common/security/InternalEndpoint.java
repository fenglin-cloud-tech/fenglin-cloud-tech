package com.fenglin.cloud.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 内部端点标记：仅允许集群内服务调用，必须携带有效服务令牌（{@code X-FL-Service-Token}）。
 *
 * <p>适用于事件投递（{@code /internal/events}）、跨域编排（{@code /api/internal/**}）等
 * 没有用户身份的调用链。校验由 {@code ServiceAuthFilter} 完成；本注解的作用是把「内部端点」
 * 从 RBAC 盲区中显式登记，使 {@link EndpointAccessInterceptor} 可以区分
 * 「服务间接口」与「漏标注的业务接口」，后者直接拒绝。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface InternalEndpoint {
}
