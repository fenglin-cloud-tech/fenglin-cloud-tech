package com.fenglin.auth.web.dto;

/**
 * OPEN-06 二期 2.1：写授权结果。authorized=false 时 message 给出拒绝原因。
 */
public record WriteAuthorizeResponse(
        boolean authorized,
        Long executionId,
        Long grantId,
        String actionCode,
        String requiredPermission,
        String message) {

    public static WriteAuthorizeResponse deny(String message) {
        return new WriteAuthorizeResponse(false, null, null, null, null, message);
    }
}
