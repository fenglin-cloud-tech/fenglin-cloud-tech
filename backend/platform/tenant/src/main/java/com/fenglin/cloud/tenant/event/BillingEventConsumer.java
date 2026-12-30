package com.fenglin.cloud.tenant.event;

import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;
import com.fenglin.cloud.tenant.billing.TenantBillingService;

/**
 * 订阅事件投影：billing 状态变更驱动租户状态与权益快照重算（停用/恢复/过期）。
 *
 * <p>与 P5 套件引擎合流：状态写 {@code tenant}，权益由套件引擎重算，单一只快照实现。
 * 通过 (consumer, eventId) 幂等，重复投递不会重复递增权益版本。</p>
 */
@Service
public class BillingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BillingEventConsumer.class);
    static final String CONSUMER = "tenant-billing-projection";
    static final String TOPIC_SUBSCRIPTION = "fl.billing.subscription.changed";

    private final TenantBillingService billing;
    private final IdempotentEventHandler idempotentEventHandler;
    private final ObjectMapper objectMapper;

    public BillingEventConsumer(TenantBillingService billing,
                                IdempotentEventHandler idempotentEventHandler,
                                ObjectMapper objectMapper) {
        this.billing = billing;
        this.idempotentEventHandler = idempotentEventHandler;
        this.objectMapper = objectMapper;
    }

    /**
     * 订阅记录，作为租户平台域内部传递的数据载体。
     */
    public record SubscriptionChanged(String tenantId, String subscriptionId, String planCode,
                                      Integer planVersion, String status, Integer seats,
                                      String changeType, String currentPeriodStart,
                                      String currentPeriodEnd) {
    }

    /**
     * 处理采集，入参依次为请求体、topic 入参。
     *
     * @param body 请求体
     *
     * @param topic topic 入参
     *
     * @return 采集
     */
    @Transactional
    public Map<String, Object> ingest(String body, String topic) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(body, EventEnvelope.class);
        } catch (JsonProcessingException ex) {
            throw ApiException.badRequest("事件信封解析失败");
        }
        String tenantId = TenantContext.requireTenantId();
        if (envelope.tenantId() != null && !envelope.tenantId().isBlank()
                && !tenantId.equals(envelope.tenantId())) {
            throw ApiException.badRequest("事件租户与请求租户不一致");
        }
        String resolvedTopic = topic == null || topic.isBlank() ? envelope.eventType() : topic;
        if (!resolvedTopic.startsWith(TOPIC_SUBSCRIPTION)) {
            return Map.of("ignored", true, "topic", resolvedTopic);
        }
        boolean handled = idempotentEventHandler.handle(CONSUMER, envelope,
                SubscriptionChanged.class, payload -> apply(payload, envelope.eventId()));
        return Map.of("handled", handled, "eventId", envelope.eventId());
    }

    private void apply(SubscriptionChanged payload, String eventId) {
        if (payload.tenantId() == null || payload.tenantId().isBlank()) {
            log.warn("订阅事件缺少 tenantId，跳过 eventId={}", eventId);
            return;
        }
        boolean handled = billing.applySubscriptionChanged(payload.tenantId(),
                payload.subscriptionId(), payload.planCode(), payload.seats(), payload.status(),
                payload.currentPeriodEnd());
        if (!handled) {
            log.warn("订阅事件租户不存在 tenantId={}，跳过", payload.tenantId());
        }
    }
}
