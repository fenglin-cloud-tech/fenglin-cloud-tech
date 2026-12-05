package com.fenglin.auth.web.dto;

/**
 * OPEN-06 二期 2.1：网关 → auth 的写授权请求（内部接口）。
 */
public record WriteAuthorizeRequest(
        Long grantId,
        String actionCode,
        Long operatorId,
        Long targetTenantId,
        String method,
        String path,
        String requestId,
        String jti,
        String switchId,
        String pov) {
}
