package com.fenglin.cloud.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 已认证端点标记：只要求调用方通过网关认证（携带有效令牌），不要求具体权限点。
 *
 * <p>用于「当前登录人上下文」类接口，例如 {@code /api/auth/me}、{@code /api/tenants/current}、
 * 授权自检（{@code /api/authz/check}）：这些接口的返回结果天然按当前身份裁剪，
 * 再挂权限点会迫使管理员为自己不管理的单元额外授权，属于过度授权。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface AuthenticatedEndpoint {
}
