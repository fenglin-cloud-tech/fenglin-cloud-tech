package com.fenglin.cloud.tenant.suite;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 行业套件错误码（设计 04 §3.2，模块 11）。
 */
public final class SuiteErrors {

    private SuiteErrors() {
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException manifestInvalid(String message) {
        return new ApiException("FL110101", message, HttpStatus.BAD_REQUEST);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException versionUnavailable(String message) {
        return new ApiException("FL110201", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException incompatible(String message) {
        return new ApiException("FL110202", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException stateConflict(String message) {
        return new ApiException("FL110203", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理租户，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 租户
     */
    public static ApiException tenantState(String message) {
        return new ApiException("FL110204", message, HttpStatus.FORBIDDEN);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException stepFailed(String message) {
        return new ApiException("FL110205", message, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    /**
     * 处理幂等，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 幂等
     */
    public static ApiException idempotencyConflict(String message) {
        return new ApiException("FL110206", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理租户编码，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 租户编码
     */
    public static ApiException tenantCodeExists(String message) {
        return new ApiException("FL110207", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException notFound(String message) {
        return new ApiException("FL110501", message, HttpStatus.NOT_FOUND);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException planNotCovered(String message) {
        return new ApiException("FL110601", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException unitNotSubscribed(String message) {
        return new ApiException("FL110602", message, HttpStatus.FORBIDDEN);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException downstreamUnavailable(String message) {
        return new ApiException("FL110701", message, HttpStatus.SERVICE_UNAVAILABLE);
    }
}
