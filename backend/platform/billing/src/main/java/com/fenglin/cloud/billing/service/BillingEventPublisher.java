package com.fenglin.cloud.billing.service;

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
 * 计费事件发布：与业务写入同一事务写入 Outbox，由中继可靠投递。
 * tenantId 显式传入：管理端操作时调用方租户上下文为空，不能依赖 TenantContext。
 */
@Service
public class BillingEventPublisher {

    public static final String TOPIC_SUBSCRIPTION_CHANGED = "fl.billing.subscription.changed";
    public static final String TOPIC_BILL_ISSUED = "fl.billing.bill.issued";
    public static final String TOPIC_PAYMENT_RECEIVED = "fl.billing.payment.received";
    public static final String TOPIC_INVOICE_ISSUED = "fl.billing.invoice.issued";
    public static final String TOPIC_ADJUSTMENT_ISSUED = "fl.billing.adjustment.issued";
    public static final String TOPIC_REFUND_UPDATED = "fl.billing.refund.updated";
    public static final String TOPIC_PAYMENT_ORDER_UPDATED = "fl.billing.payment.order.updated";

    private final OutboxStore outboxStore;
    private final Clock clock;

    public BillingEventPublisher(OutboxStore outboxStore, Clock clock) {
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
        outboxStore.append(topic, new EventEnvelope(eventId, topic + ".v1", 1, "fl-mid-billing",
                tenantId, TenantContext.userId(), TenantContext.userName(), TenantContext.clientId(),
                TenantContext.requestId(), now, data));
        return eventId;
    }
}
