package com.fenglin.cloud.eventbus.service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.dao.OutboxStore;

/**
 * 审计客户端实现：不再同步 HTTP 直投，而是把审计事件写入本地 Outbox，
 * 与业务写入同事务提交，避免审计丢失（P1 决策 ADR-P1-003）。
 */
public class OutboxAuditClient implements AuditClient {

    public static final String TOPIC = "fl.audit.event";
    public static final String EVENT_TYPE = "fl.audit.event";
    public static final int SCHEMA_VERSION = 1;

    private final OutboxStore outboxStore;
    private final ObjectMapper objectMapper;
    private final String source;

    public OutboxAuditClient(OutboxStore outboxStore, ObjectMapper objectMapper, String source) {
        this.outboxStore = outboxStore;
        this.objectMapper = objectMapper;
        this.source = source;
    }

    @Override
    public void record(AuditEvent event) {
        AuditEvent resolved = new AuditEvent(
                event.id() == null || event.id().isBlank() ? newEventId() : event.id(),
                coalesce(event.tenantId(), TenantContext.tenantId()),
                coalesce(event.actorId(), TenantContext.userId()),
                coalesce(event.actorName(), TenantContext.userName()),
                coalesce(event.clientId(), TenantContext.clientId()),
                event.action(),
                event.objectType(),
                event.objectId(),
                event.result(),
                event.detail(),
                coalesce(event.requestId(), TenantContext.requestId()),
                event.ip(),
                event.occurredAt() == null ? Instant.now() : event.occurredAt());

        Map<String, Object> payload = objectMapper.convertValue(resolved,
                new TypeReference<Map<String, Object>>() {
                });
        outboxStore.append(TOPIC, new EventEnvelope(resolved.id(), EVENT_TYPE, SCHEMA_VERSION,
                source, resolved.tenantId(), resolved.actorId(), resolved.actorName(),
                resolved.clientId(), resolved.requestId(), resolved.occurredAt(), payload));
    }

    public static String newEventId() {
        return "evt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    private static String coalesce(String value, String fallback) {
        return value != null && !value.isBlank() ? value : fallback;
    }
}
