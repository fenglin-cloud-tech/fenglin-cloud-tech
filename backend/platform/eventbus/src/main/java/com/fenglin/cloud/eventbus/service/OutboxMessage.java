package com.fenglin.cloud.eventbus.service;

import java.time.Instant;

/**
 * 从 outbox_event 读取出的待投递消息。
 */
public record OutboxMessage(
                            String id,
                            String topic,
                            String eventType,
                            String tenantId,
                            String payload,
                            int attempts,
                            Instant createdAt) {
}
