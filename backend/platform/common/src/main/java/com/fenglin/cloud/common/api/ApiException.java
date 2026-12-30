package com.fenglin.cloud.common.api;

import org.springframework.http.HttpStatus;

/**
 * 业务异常：错误码遵循架构文档 6.5 节（FL + 模块 + 类别 + 序号）。
 */
public class ApiException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public ApiException(String code, String message, HttpStatus status) {
        super(message);
        this.code = code;
        this.status = status;
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException unauthorized(String message) {
        return new ApiException("FL100401", message, HttpStatus.UNAUTHORIZED);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException forbidden(String message) {
        return new ApiException("FL100403", message, HttpStatus.FORBIDDEN);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException notFound(String message) {
        return new ApiException("FL100404", message, HttpStatus.NOT_FOUND);
    }

    /**
     * 处理请求体，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 请求体
     */
    public static ApiException badRequest(String message) {
        return new ApiException("FL100400", message, HttpStatus.BAD_REQUEST);
    }

    /**
     * 请求语义合法但业务前置条件不满足（如员工档案不存在、组织字段被手工提交）。
     */
    public static ApiException unprocessable(String message) {
        return new ApiException("FL100422", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }

    /**
     * 服务端容量保护：并发/队列已达上限，调用方可稍后重试（非业务语义错误）。
     */
    public static ApiException serviceUnavailable(String message) {
        return new ApiException("FL100503", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
