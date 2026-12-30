package com.fenglin.cloud.integration.webhook;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.integration.config.IntegrationProperties;
import com.fenglin.cloud.integration.deadletter.DeadLetterService;
import com.fenglin.cloud.integration.support.Json;

/**
 * Webhook 投递工作线程：签名、8 次退避、熔断、死信（设计 02 §7）。
 */
@Service
public class WebhookDeliveryService {

    private final WebhookRepository repository;
    private final WebhookSecretCipher secretCipher;
    private final WebhookSender sender;
    private final WebhookCircuitBreaker circuitBreaker;
    private final DeadLetterService deadLetterService;
    private final IntegrationProperties properties;
    private final AuditClient auditClient;
    private final Json json;

    public WebhookDeliveryService(WebhookRepository repository, WebhookSecretCipher secretCipher,
                                  WebhookSender sender, WebhookCircuitBreaker circuitBreaker,
                                  DeadLetterService deadLetterService,
                                  IntegrationProperties properties, AuditClient auditClient,
                                  Json json) {
        this.repository = repository;
        this.secretCipher = secretCipher;
        this.sender = sender;
        this.circuitBreaker = circuitBreaker;
        this.deadLetterService = deadLetterService;
        this.properties = properties;
        this.auditClient = auditClient;
        this.json = json;
    }

    /**
     * 处理相关数据。
     */
    @Scheduled(fixedDelayString = "${fl.integration.webhook.worker-delay-ms:5000}")
    public void tick() {
        if (!properties.getWebhook().isWorkerEnabled()) {
            return;
        }
        deliverDue(50);
    }

    /** 投递一批到期记录，返回实际尝试数。 */
    public int deliverDue(int limit) {
        List<WebhookRepository.DeliveryRow> due = repository
                .claimDue(Instant.now(), Math.max(1, limit));
        int attempted = 0;
        for (WebhookRepository.DeliveryRow delivery : due) {
            try {
                if (attempt(delivery)) {
                    attempted++;
                }
            } catch (RuntimeException ex) {
                audit("connector.webhook.delivery.error", delivery.deliveryId(),
                        ex.getClass().getSimpleName());
            }
        }
        return attempted;
    }

    /** 单条投递（重放后可由测试/运维立即触发）。 */
    public boolean deliverOne(String tenantId, String deliveryId) {
        return repository.findDelivery(tenantId, deliveryId)
                .map(this::attempt).orElse(false);
    }

    private boolean attempt(WebhookRepository.DeliveryRow delivery) {
        WebhookRepository.SubscriptionRow subscription = repository
                .findSubscriptionById(delivery.subscriptionId()).orElse(null);
        if (subscription == null || "DISABLED".equals(subscription.status())) {
            repository.markDropped(delivery.tenantId(), delivery.deliveryId(),
                    "订阅不存在或已停用");
            return false;
        }
        Instant now = Instant.now();
        if ("PAUSED".equals(subscription.status())) {
            if (subscription.pausedUntil() != null && subscription.pausedUntil().isAfter(now)) {
                repository.markRetry(delivery.tenantId(), delivery.deliveryId(),
                        delivery.attempts(), subscription.pausedUntil(), null, "订阅熔断暂停中");
                return false;
            }
            repository.updateBreaker(subscription.subscriptionId(), 0, "ACTIVE", null);
            circuitBreaker.reset(subscription.subscriptionId());
        }
        if (!repository.markDelivering(delivery.tenantId(), delivery.deliveryId())) {
            return false;
        }
        int attempt = delivery.attempts() + 1;
        String body;
        try {
            body = secretCipher.decryptPayload(delivery.deliveryId(),
                    delivery.payloadCipher());
        } catch (RuntimeException ex) {
            repository.markDead(delivery.tenantId(), delivery.deliveryId(), attempt, null,
                    "投递体解密失败");
            createDeadLetter(delivery, "{}", attempt, "投递体解密失败");
            return false;
        }
        Map<String, String> headers = headers(subscription, delivery, body);
        WebhookSender.SendResult result = sender.send(subscription.url(), headers, body,
                subscription.timeoutMs());
        if (result.success()) {
            repository.markSuccess(delivery.tenantId(), delivery.deliveryId(), attempt);
            repository.resetFailures(subscription.subscriptionId());
            circuitBreaker.recordSuccess(subscription.subscriptionId());
            return true;
        }
        circuit(subscription, result);
        if (!result.retryable() || attempt >= subscription.maxAttempts()) {
            repository.markDead(delivery.tenantId(), delivery.deliveryId(), attempt,
                    result.httpStatus(), result.error());
            createDeadLetter(delivery, body, attempt, result.error());
            return false;
        }
        Duration delay = WebhookBackoff.jitter(
                WebhookBackoff.delayAfterFailure(attempt),
                ThreadLocalRandom.current().nextDouble());
        repository.markRetry(delivery.tenantId(), delivery.deliveryId(), attempt,
                Instant.now().plus(delay), result.httpStatus(), result.error());
        return true;
    }

    private void circuit(WebhookRepository.SubscriptionRow subscription,
                         WebhookSender.SendResult result) {
        boolean pause = circuitBreaker.recordFailure(subscription.subscriptionId(),
                properties.getWebhook().getCircuitConsecutiveFailures(),
                properties.getWebhook().getCircuitWindowSeconds());
        int consecutive = circuitBreaker.consecutiveFailures(subscription.subscriptionId());
        if (pause) {
            Instant until = Instant.now().plus(
                    Duration.ofMinutes(properties.getWebhook().getPauseMinutes()));
            repository.updateBreaker(subscription.subscriptionId(), consecutive, "PAUSED", until);
            audit("connector.webhook.circuit.pause", subscription.subscriptionId(),
                    "consecutiveFailures=" + consecutive + "，pausedUntil=" + until);
        } else {
            repository.updateBreaker(subscription.subscriptionId(), consecutive,
                    subscription.status(), subscription.pausedUntil());
        }
    }

    private Map<String, String> headers(WebhookRepository.SubscriptionRow subscription,
                                        WebhookRepository.DeliveryRow delivery, String body) {
        long timestamp = Instant.now().getEpochSecond();
        String secret = secretCipher.decryptSecret(subscription.subscriptionId(),
                subscription.secretCipher());
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("X-FL-Signature", WebhookSigner.header(secret, timestamp, body));
        headers.put("X-FL-Delivery-Id", delivery.deliveryId());
        headers.put("X-FL-Event-Id", delivery.eventId());
        headers.put("X-FL-Tenant", delivery.tenantId());
        if (subscription.headersJson() != null && !subscription.headersJson().isBlank()) {
            json.readMap(subscription.headersJson()).forEach((name, value) -> {
                if (!name.toLowerCase().startsWith("x-fl-")
                        && !name.equalsIgnoreCase("content-type")) {
                    headers.put(name, String.valueOf(value));
                }
            });
        }
        return headers;
    }

    private void createDeadLetter(WebhookRepository.DeliveryRow delivery, String body,
                                  int attempts, String error) {
        deadLetterService.create(delivery.tenantId(), delivery.instanceId(), "WEBHOOK",
                delivery.deliveryId(), "FL140104",
                error == null ? "Webhook 投递失败" : error, body, attempts);
    }

    private void audit(String action, String objectId, String detail) {
        auditClient.record(AuditEvent.of(action, "webhook_delivery", objectId, "SUCCESS", detail));
    }
}
