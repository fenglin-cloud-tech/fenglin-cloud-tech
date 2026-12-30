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

    public record SubscriptionRequest(String objectCode, List<String> events, String url,
                                      Map<String, String> headers, Integer maxAttempts,
                                      Integer timeoutMs, String ordering) {
    }

    public record SubscriptionView(String subscriptionId, String instanceId, String objectCode,
                                   List<String> events, String url, String status,
                                   String secretLast4, String secret, Instant createdAt) {
    }

    public record DeliveryView(String deliveryId, String subscriptionId, String eventId,
                               String status, int attempts, Instant nextAttemptAt,
                               Integer lastHttpStatus, String lastError, Instant createdAt) {
    }
}
