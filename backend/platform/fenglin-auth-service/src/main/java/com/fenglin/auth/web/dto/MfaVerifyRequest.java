package com.fenglin.auth.web.dto;

import jakarta.validation.constraints.NotBlank;

/** OPEN-06 P2-1：登录二步验证。mfa_token 来自 /sso/login 的 401 响应。 */
public record MfaVerifyRequest(
        @NotBlank(message = "mfa_token 不能为空") String mfaToken,
        @NotBlank(message = "验证码不能为空") String code,
        String method) {
}
