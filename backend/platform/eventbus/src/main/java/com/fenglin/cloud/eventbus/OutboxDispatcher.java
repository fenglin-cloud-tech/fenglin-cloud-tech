package com.fenglin.cloud.eventbus;

/**
 * Outbox 消息投递器：审计走 HTTP 审计中心，领域事件走事件总线传输适配器。
 */
public interface OutboxDispatcher {

    void dispatch(OutboxMessage message) throws Exception;
}
