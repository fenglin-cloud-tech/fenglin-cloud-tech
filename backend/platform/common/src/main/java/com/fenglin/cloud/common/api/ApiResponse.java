package com.fenglin.cloud.common.api;

import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 统一响应体：{ code, message, requestId, data }。
 */
public record ApiResponse<T>(String code, String message, String requestId, T data) {

    /**
     * 处理相关数据，入参依次为数据。
     *
     * @param data 数据
     *
     * @return 相关数据
     */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("OK", "success", TenantContext.requestId(), data);
    }

    /**
     * 处理相关数据，入参依次为编码、消息。
     *
     * @param code 编码
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static <T> ApiResponse<T> fail(String code, String message) {
        return new ApiResponse<>(code, message, TenantContext.requestId(), null);
    }
}
