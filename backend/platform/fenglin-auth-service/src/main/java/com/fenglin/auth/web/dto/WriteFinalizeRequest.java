package com.fenglin.auth.web.dto;

/**
 * OPEN-06 二期 2.1：网关回填执行失败（内部接口）。
 */
public record WriteFinalizeRequest(String result, String errorMessage) {
}
