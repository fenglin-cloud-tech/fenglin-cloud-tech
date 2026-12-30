package com.fenglin.cloud.tenant.event;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.dao.OutboxStore;

/**
 * 租户域事件：显式 tenantId 写入 Outbox（管理端上下文与目标租户不同）。
 */
@Service
public class TenantEventPublisher {

    private final OutboxStore outboxStore;
    private final Clock clock;

    public TenantEventPublisher(OutboxStore outboxStore, Clock clock) {
        this.outboxStore = outboxStore;
        this.clock = clock;
    }

    /**
     * 发布相关数据，入参依次为topic 入参、租户标识、事件载荷。
     *
     * @param topic topic 入参
     *
     * @param tenantId 租户标识
     *
     * @param payload 事件载荷
     *
     * @return 相关数据
     */
    public String publish(String topic, String tenantId, Map<String, Object> payload) {
        String eventId = "evt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Instant now = Instant.now(clock);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        if (payload != null) {
            data.putAll(payload);
        }
        outboxStore.append(topic, new EventEnvelope(eventId, topic + ".v1", 1, "fl-mid-tenant",
                tenantId, TenantContext.userId(), TenantContext.userName(), TenantContext.clientId(),
                TenantContext.requestId(), now, data));
        return eventId;
    }
}
