package com.fenglin.cloud.eventbus.service;

/**
 * 事件投递失败（传输层重试语义）：由事件传输适配器抛出，Outbox 中继据此退避重投。
 *
 * <p>统一为运行时异常，避免 {@code throws Exception} 污染接口签名；保留原始原因便于定位。</p>
 */
public class EventDeliveryException extends RuntimeException {

    public EventDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }

    public EventDeliveryException(String message) {
        super(message);
    }
}
