package com.fenglin.cloud.common.audit;

import java.time.Instant;

/**
 * 审计事件。P1 起由 fl-eventbus 写入事务性 Outbox 后可靠投递审计中心
 * （事件契约见 ecosystem/contracts/events/fl.audit.event.v1.schema.json）。
 */
public record AuditEvent(
        String id,
        String tenantId,
        String actorId,
        String actorName,
        String clientId,
        String action,
        String objectType,
        String objectId,
        String result,
        String detail,
        String requestId,
        String ip,
        Instant occurredAt) {

    public static AuditEvent of(String action, String objectType, String objectId,
                                String result, String detail) {
        return new AuditEvent(null, null, null, null, null, action, objectType, objectId,
                result, detail, null, null, Instant.now());
    }
}
