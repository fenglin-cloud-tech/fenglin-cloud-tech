package com.fenglin.cloud.eventbus.event;

/**
 * Outbox 追加完成事件：用于在事务提交后立即触发一次内联投递，
 * 保证本地开发与冒烟测试无需等待轮询周期。
 */
public record OutboxAppendedEvent(String id, String topic) {
}
