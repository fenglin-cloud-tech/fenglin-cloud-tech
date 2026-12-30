package com.fenglin.cloud.eventbus;

/**
 * 事件总线传输适配器。本地默认 LoggingEventTransport，生产使用 KafkaEventTransport。
 */
public interface EventTransport {

    void send(OutboxMessage message) throws Exception;
}
