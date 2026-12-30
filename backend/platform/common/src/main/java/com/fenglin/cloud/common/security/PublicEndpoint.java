package com.fenglin.cloud.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 公开端点标记：无需用户身份即可访问，仅限登录/激活/回调等无法携带令牌的场景。
 *
 * <p>使用约束：标注即等于放弃用户级鉴权，必须同时满足其一：
 * <ul>
 *   <li>由网关白名单直接放行（登录、MFA、支付回调）；</li>
 *   <li>请求自带可验证凭据（支付渠道签名、连接器实例密钥）。</li>
 * </ul>
 * 标注位置由 {@link EndpointAccessInterceptor} 强制：未标注 {@code @RequirePermission} 且
 * 未标注任何访问策略的端点一律拒绝（fail-closed），避免新增端点默认裸奔。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicEndpoint {
}
