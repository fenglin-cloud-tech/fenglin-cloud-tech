package com.fenglin.cloud.tenant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.event.EventEnvelope;
import com.fenglin.cloud.event.IdempotentEventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * 订阅事件投影：billing 状态变更驱动租户状态与权益重算（停用/恢复/过期）。
 * 通过 (consumer, eventId) 幂等，重复投递不会重复递增权益版本。
 */
@Service
public class BillingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BillingEventConsumer.class);
    static final String CONSUMER = "tenant-billing-projection";
    static final String TOPIC_SUBSCRIPTION = "fl.billing.subscription.changed";

    private final TenantRepository repository;
    private final TenantEntitlementService entitlements;
    private final IdempotentEventHandler idempotentEventHandler;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public BillingEventConsumer(TenantRepository repository, TenantEntitlementService entitlements,
                                IdempotentEventHandler idempotentEventHandler,
                                ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.entitlements = entitlements;
        this.idempotentEventHandler = idempotentEventHandler;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public record SubscriptionChanged(String tenantId, String subscriptionId, String planCode,
                                      Integer planVersion, String status, Integer seats,
                                      String changeType, String currentPeriodStart,
                                      String currentPeriodEnd) {
    }

    @Transactional
    public Map<String, Object> ingest(String body, String topic) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(body, EventEnvelope.class);
        } catch (Exception ex) {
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
        repository.findTenantById(payload.tenantId()).ifPresentOrElse(tenant -> {
            String mapped = mapTenantStatus(payload.status());
            if (mapped != null) {
                repository.updateTenantStatus(payload.tenantId(), mapped, Instant.now(clock));
            }
            if (payload.subscriptionId() != null) {
                repository.updateTenantSubscription(payload.tenantId(), payload.subscriptionId(),
                        payload.planCode(), payload.seats() == null ? tenant.seatQuota()
                                : payload.seats(),
                        tenant.trialExpireAt(), parse(payload.currentPeriodEnd()),
                        Instant.now(clock));
            }
            entitlements.recompute(payload.tenantId());
        }, () -> log.warn("订阅事件租户不存在 tenantId={}，跳过", payload.tenantId()));
    }

    private static String mapTenantStatus(String subscriptionStatus) {
        if (subscriptionStatus == null) {
            return null;
        }
        return switch (subscriptionStatus) {
            case "TRIAL", "ACTIVE", "PAST_DUE" -> "ACTIVE";
            case "SUSPENDED" -> "SUSPENDED";
            case "EXPIRED" -> "FROZEN";
            // CANCELLED：保留期内仍可用，到期由续费任务转 EXPIRED 再冻结
            default -> null;
        };
    }

    private static Instant parse(String value) {
        try {
            return value == null || value.isBlank() ? null : Instant.parse(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
