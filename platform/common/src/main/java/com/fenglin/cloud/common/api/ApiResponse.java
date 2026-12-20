package com.fenglin.cloud.common.api;

import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 统一响应体：{ code, message, requestId, data }。
 */
public record ApiResponse<T>(String code, String message, String requestId, T data) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("OK", "success", TenantContext.requestId(), data);
    }

    public static <T> ApiResponse<T> fail(String code, String message) {
        return new ApiResponse<>(code, message, TenantContext.requestId(), null);
    }
}
