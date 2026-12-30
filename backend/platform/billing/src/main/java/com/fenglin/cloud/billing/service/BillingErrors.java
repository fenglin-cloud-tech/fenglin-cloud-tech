package com.fenglin.cloud.billing.service;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 计费错误码（设计文档 04 §3.2）：只增不改。
 */
public final class BillingErrors {

    private BillingErrors() {
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException invalid(String message) {
        return new ApiException("FL120101", message, HttpStatus.BAD_REQUEST);
    }

    /**
     * 处理订阅，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 订阅
     */
    public static ApiException subscriptionState(String message) {
        return new ApiException("FL120201", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException billIssued(String message) {
        return new ApiException("FL120202", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理发票，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 发票
     */
    public static ApiException invoiceInvalid(String message) {
        return new ApiException("FL120203", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException forbidden(String message) {
        return new ApiException("FL120301", message, HttpStatus.FORBIDDEN);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException notFound(String message) {
        return new ApiException("FL120501", message, HttpStatus.NOT_FOUND);
    }

    /**
     * 处理席位，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 席位
     */
    public static ApiException seatExceeded(String message) {
        return new ApiException("FL120601", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException unitNotAddon(String message) {
        return new ApiException("FL120602", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 相关数据
     */
    public static ApiException unavailable(String message) {
        return new ApiException("FL120701", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    /**
     * 处理幂等，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 幂等
     */
    public static ApiException idempotency(String message) {
        return new ApiException("FL120801", message, HttpStatus.CONFLICT);
    }

    /**
     * 处理套件，入参依次为消息。
     *
     * @param message 消息
     *
     * @return 套件
     */
    public static ApiException suiteUnitMissing(String message) {
        return new ApiException("FL110601", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** 外部渠道（支付/税控）未配置或调用失败；调用方可降级到线下/人工流程。 */
    public static ApiException gatewayUnavailable(String message) {
        return new ApiException("FL120702", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    /** 渠道未开通：业务需改用线下登记，而不是报系统故障。 */
    public static ApiException channelNotConfigured(String message) {
        return new ApiException("FL120703", message, HttpStatus.CONFLICT);
    }
}
