package com.fenglin.cloud.eventbus;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 领域事件发布入口：业务服务通过它写入 Outbox，由中继投递到 Kafka 或本地日志适配器。
 */
public class DomainEventPublisher {

    private final OutboxStore outboxStore;
    private final String source;

    public DomainEventPublisher(OutboxStore outboxStore, String source) {
        this.outboxStore = outboxStore;
        this.source = source;
    }

    public String publish(String topic, String eventType, Map<String, Object> payload) {
        String eventId = "evt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Instant now = Instant.now();
        outboxStore.append(topic, new EventEnvelope(eventId, eventType, 1, source,
                TenantContext.tenantId(), TenantContext.userId(), TenantContext.userName(),
                TenantContext.clientId(), TenantContext.requestId(), now, payload));
        return eventId;
    }
}
