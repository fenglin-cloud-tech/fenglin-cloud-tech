package com.fenglin.auth.web.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * OPEN-06 二期 P2-2：罢免平台运维。
 */
public record RevokeOperatorRequest(@NotBlank String reason) {
}
