package com.fenglin.auth.web.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * OPEN-06 二期 2.1：撤销写工单。
 */
public record RevokeWriteGrantRequest(@NotBlank String reason) {
}
