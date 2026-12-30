package com.fenglin.cloud.integration.webhook;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Webhook API DTO（contracts/connector.openapi.yaml Webhook）。
 */
public final class WebhookDtos {

    private WebhookDtos() {
    }

    /**
     * 订阅请求体，字段与契约 schema 一一对应。
     */
    public record SubscriptionRequest(String objectCode, List<String> events, String url,
                                      Map<String, String> headers, Integer maxAttempts,
                                      Integer timeoutMs, String ordering) {
    }

    /**
     * 订阅视图对象，仅承载对外展示字段。
     */
    public record SubscriptionView(String subscriptionId, String instanceId, String objectCode,
                                   List<String> events, String url, String status,
                                   String secretLast4, String secret, Instant createdAt) {
    }

    /**
     * 集成平台视图对象，仅承载对外展示字段。
     */
    public record DeliveryView(String deliveryId, String subscriptionId, String eventId,
                               String status, int attempts, Instant nextAttemptAt,
                               Integer lastHttpStatus, String lastError, Instant createdAt) {
    }
}
