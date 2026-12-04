package com.fenglin.auth.web.dto;

import jakarta.validation.constraints.NotBlank;

/** OPEN-06 P2-1：绑定确认、关闭 MFA、重新生成恢复码时提交当前验证码。 */
public record MfaCodeRequest(
        @NotBlank(message = "验证码不能为空") String code,
        String method) {
}
