package com.fenglin.cloud.eventbus.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 跨服务事件信封（契约见 ecosystem/contracts/events/event-envelope.schema.json）。
 * payload 只放业务字段，公共字段由信封承载，便于统一鉴权、追踪与重放。
 */
public record EventEnvelope(
                            String eventId,
                            String eventType,
                            int schemaVersion,
                            String source,
                            String tenantId,
                            String actorId,
                            String actorName,
                            String clientId,
                            String requestId,
                            Instant occurredAt,
                            Map<String, Object> payload) {

    public EventEnvelope {
        payload = payload == null ? Map.of() : new LinkedHashMap<>(payload);
    }
}
