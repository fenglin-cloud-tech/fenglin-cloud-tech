package com.fenglin.cloud.integration.webhook;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.ConnectorCatalogRepository;
import com.fenglin.cloud.integration.instance.EndpointPolicy;
import com.fenglin.cloud.integration.instance.InstanceRepository;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.Ids;
import com.fenglin.cloud.integration.support.IntegrationErrors;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.support.Pages.PageInfo;
import com.fenglin.cloud.integration.support.Pages.Paged;
import com.fenglin.cloud.integration.webhook.WebhookDtos.DeliveryView;
import com.fenglin.cloud.integration.webhook.WebhookDtos.SubscriptionRequest;
import com.fenglin.cloud.integration.webhook.WebhookDtos.SubscriptionView;

/**
 * Webhook 订阅与投递登记（设计 02 §7）。
 */
@Service
public class WebhookService {

    private static final List<String> ALLOWED_EVENTS = List.of(
            "created", "updated", "deleted", "sync.failed", "sync.succeeded");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final WebhookRepository repository;
    private final WebhookSecretCipher secretCipher;
    private final InstanceRepository instanceRepository;
    private final ConnectorCatalogRepository catalogRepository;
    private final EndpointPolicy endpointPolicy;
    private final AuditClient auditClient;
    private final Json json;
    private final Clock clock;

    public WebhookService(WebhookRepository repository, WebhookSecretCipher secretCipher,
                          InstanceRepository instanceRepository,
                          ConnectorCatalogRepository catalogRepository,
                          EndpointPolicy endpointPolicy, AuditClient auditClient, Json json,
                          Clock clock) {
        this.repository = repository;
        this.secretCipher = secretCipher;
        this.instanceRepository = instanceRepository;
        this.catalogRepository = catalogRepository;
        this.endpointPolicy = endpointPolicy;
        this.auditClient = auditClient;
        this.json = json;
        this.clock = clock;
    }

    /**
     * 创建相关数据，入参依次为实例、请求体。
     *
     * @param instanceId 实例
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SubscriptionView create(String instanceId, SubscriptionRequest request) {
        String tenantId = TenantContext.requireTenantId();
        InstanceRepository.InstanceRow instance = instanceRepository.find(tenantId, instanceId)
                .orElseThrow(() -> ApiException.notFound("连接器实例不存在：" + instanceId));
        if (request == null || request.objectCode() == null || request.objectCode().isBlank()) {
            throw IntegrationErrors.invalidInstance("objectCode 必填");
        }
        ConnectorDefinition definition = catalogRepository.find(instance.connectorCode())
                .orElseThrow(() -> IntegrationErrors.invalidInstance("连接器目录缺失"));
        if (definition.object(request.objectCode()) == null) {
            throw IntegrationErrors.invalidInstance(
                    "连接器未声明对象：" + request.objectCode());
        }
        List<String> events = request.events();
        if (events == null || events.isEmpty()) {
            throw IntegrationErrors.invalidInstance("events 至少需要 1 个");
        }
        for (String event : events) {
            if (!ALLOWED_EVENTS.contains(event)) {
                throw IntegrationErrors.invalidInstance("不支持的事件类型：" + event);
            }
        }
        endpointPolicy.validateWebhookUrl(request.url());
        int maxAttempts = request.maxAttempts() == null ? 8 : request.maxAttempts();
        if (maxAttempts < 1 || maxAttempts > 12) {
            throw IntegrationErrors.invalidInstance("maxAttempts 需在 1~12");
        }
        int timeoutMs = request.timeoutMs() == null ? 5000 : request.timeoutMs();
        if (timeoutMs < 1000 || timeoutMs > 15000) {
            throw IntegrationErrors.invalidInstance("timeoutMs 需在 1000~15000");
        }
        String ordering = request.ordering() == null ? "PER_OBJECT"
                : request.ordering().toUpperCase();
        if (!List.of("NONE", "PER_OBJECT").contains(ordering)) {
            throw IntegrationErrors.invalidInstance("ordering 只能是 NONE / PER_OBJECT");
        }
        Map<String, String> headers = request.headers() == null ? Map.of() : request.headers();
        if (headers.size() > 10) {
            throw IntegrationErrors.invalidInstance("自定义请求头不能超过 10 个");
        }
        String plaintextSecret = randomSecret();
        String subscriptionId = Ids.newId("whs_");
        Instant now = Instant.now(clock);
        WebhookRepository.SubscriptionRow row = new WebhookRepository.SubscriptionRow(
                subscriptionId, tenantId, instanceId, request.objectCode(), List.copyOf(events),
                request.url().trim(), secretCipher.encryptSecret(subscriptionId, plaintextSecret),
                plaintextSecret.substring(plaintextSecret.length() - 4), json.write(headers),
                ordering, maxAttempts, timeoutMs, "ACTIVE", 0, null, now, now);
        repository.insertSubscription(row);
        audit("connector.webhook.create", subscriptionId,
                "objectCode=" + request.objectCode() + ",events=" + String.join(",", events));
        return view(row, plaintextSecret);
    }

    /**
     * 查询列表相关数据，入参依次为实例。
     *
     * @param instanceId 实例
     *
     * @return 相关数据
     */
    public List<SubscriptionView> list(String instanceId) {
        String tenantId = TenantContext.requireTenantId();
        return repository.listSubscriptions(tenantId, instanceId).stream()
                .map(row -> view(row, null)).toList();
    }

    public Paged<DeliveryView> listDeliveries(String subscriptionId, String status, int page,
                                              int size) {
        String tenantId = TenantContext.requireTenantId();
        List<DeliveryView> items = repository
                .listDeliveries(tenantId, subscriptionId, status, (page - 1) * size, size)
                .stream().map(this::deliveryView).toList();
        return new Paged<>(items,
                new PageInfo(page, size,
                        repository.countDeliveries(tenantId, subscriptionId, status)));
    }

    /**
     * 处理相关数据，入参依次为deliveryId 入参。
     *
     * @param deliveryId deliveryId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public DeliveryView replayDelivery(String deliveryId) {
        String tenantId = TenantContext.requireTenantId();
        WebhookRepository.DeliveryRow delivery = repository.findDelivery(tenantId, deliveryId)
                .orElseThrow(() -> ApiException.notFound("投递记录不存在：" + deliveryId));
        if (!"DEAD".equals(delivery.status())) {
            throw IntegrationErrors.replayRejected("仅 DEAD 状态的投递可重放，当前状态："
                    + delivery.status());
        }
        repository.resetForReplay(tenantId, deliveryId);
        audit("connector.webhook.replay", deliveryId, "eventId=" + delivery.eventId());
        return repository.findDelivery(tenantId, deliveryId).map(this::deliveryView)
                .orElseThrow();
    }

    /**
     * 记录级事件入队：为匹配的 ACTIVE 订阅各生成一条投递（唯一键幂等）。
     *
     * @return 新建投递数量
     */
    public int enqueueEvent(String tenantId, String instanceId, String connectorCode,
                            String objectCode, String externalId, String event, int version,
                            Instant occurredAt, Integer mappingVersion, String origin,
                            List<String> changedFields, Map<String, Object> payload) {
        List<WebhookRepository.SubscriptionRow> subscriptions = repository
                .activeSubscriptions(tenantId, instanceId, objectCode, event);
        if (subscriptions.isEmpty()) {
            return 0;
        }
        String eventId = Ids.newId("evt_");
        Map<String, Object> envelope = WebhookEnvelope.build(eventId, tenantId, instanceId,
                connectorCode, objectCode, externalId, event, version, occurredAt,
                mappingVersion, origin, changedFields, payload);
        String body = json.write(envelope);
        int created = 0;
        for (WebhookRepository.SubscriptionRow subscription : subscriptions) {
            String deliveryId = Ids.newId("dlv_");
            WebhookRepository.DeliveryRow row = new WebhookRepository.DeliveryRow(
                    deliveryId, tenantId, subscription.subscriptionId(), instanceId, objectCode,
                    eventId, event, "PENDING", 0, Instant.now(clock),
                    null, null, secretCipher.encryptPayload(deliveryId, body),
                    Instant.now(clock), Instant.now(clock));
            if (repository.insertDelivery(row)) {
                created++;
            }
        }
        return created;
    }

    /**
     * 处理视图，入参依次为row 入参、密钥。
     *
     * @param row row 入参
     *
     * @param plaintextSecret 密钥
     *
     * @return 视图
     */
    public SubscriptionView view(WebhookRepository.SubscriptionRow row, String plaintextSecret) {
        return new SubscriptionView(row.subscriptionId(), row.instanceId(), row.objectCode(),
                row.events(), row.url(), row.status(), row.secretLast4(), plaintextSecret,
                row.createdAt());
    }

    /**
     * 处理视图，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 视图
     */
    public DeliveryView deliveryView(WebhookRepository.DeliveryRow row) {
        return new DeliveryView(row.deliveryId(), row.subscriptionId(), row.eventId(),
                row.status(), row.attempts(), row.nextAttemptAt(), row.lastHttpStatus(),
                row.lastError(), row.createdAt());
    }

    /**
     * 处理相关数据，入参依次为事件载荷。
     *
     * @param payload 事件载荷
     *
     * @return 相关数据
     */
    public String payloadHash(String payload) {
        return Hashing.sha256(payload);
    }

    private String randomSecret() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void audit(String action, String objectId, String detail) {
        auditClient.record(AuditEvent.of(action, "webhook_subscription", objectId, "SUCCESS", detail));
    }
}
