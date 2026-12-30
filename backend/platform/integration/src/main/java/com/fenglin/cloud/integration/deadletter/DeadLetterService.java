package com.fenglin.cloud.integration.deadletter;

import java.time.Instant;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.integration.support.Hashing;
import com.fenglin.cloud.integration.support.IntegrationErrors;
import com.fenglin.cloud.integration.support.Json;
import com.fenglin.cloud.integration.sync.SyncRecordRepository;
import com.fenglin.cloud.integration.webhook.WebhookRepository;

/**
 * 死信处置（设计 02 §8）：创建去重、人工重放（幂等）、丢弃（必填原因）、全量审计。
 */
@Service
public class DeadLetterService {

    private final DeadLetterRepository repository;
    private final WebhookRepository webhookRepository;
    private final SyncRecordRepository recordRepository;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final Json json;

    public DeadLetterService(DeadLetterRepository repository, WebhookRepository webhookRepository,
                             SyncRecordRepository recordRepository,
                             DomainEventPublisher eventPublisher, AuditClient auditClient,
                             Json json) {
        this.repository = repository;
        this.webhookRepository = webhookRepository;
        this.recordRepository = recordRepository;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.json = json;
    }

    /** 创建死信（同 hash 的 OPEN 死信去重）。 */
    @Transactional
    public String create(String tenantId, String instanceId, String source, String refId,
                         String errorCode, String errorMessage, String payloadJson, int attempts) {
        String hash = Hashing.sha256(payloadJson == null ? "" : payloadJson);
        var existing = repository.findOpenByHash(tenantId, source, hash);
        if (existing.isPresent()) {
            return existing.get();
        }
        DeadLetterRepository.DeadLetterRow row = repository.insert(tenantId, instanceId, source,
                refId, errorCode, errorMessage, payloadJson, hash, attempts);
        eventPublisher.publish("fl.integration.deadletter.created.v1",
                "fl.integration.deadletter.created.v1",
                Map.of("deadLetterId", row.deadLetterId(), "source", source,
                        "refId", refId, "errorCode", errorCode));
        return row.deadLetterId();
    }

    /**
     * 处理相关数据，入参依次为死信信件。
     *
     * @param deadLetterId 死信信件
     *
     * @return 相关数据
     */
    @Transactional
    public DeadLetterRepository.DeadLetterRow replay(String deadLetterId) {
        String tenantId = TenantContext.requireTenantId();
        DeadLetterRepository.DeadLetterRow row = repository.find(tenantId, deadLetterId)
                .orElseThrow(() -> ApiException.notFound(
                        "死信不存在：" + deadLetterId));
        if (!"OPEN".equals(row.status())) {
            throw IntegrationErrors.replayRejected("死信已重放或已丢弃：" + row.status());
        }
        if (repository.hasReplayedHash(tenantId, row.payloadHash(), deadLetterId)) {
            throw IntegrationErrors.replayRejected("相同内容已重放成功，不重复写业务");
        }
        if (row.payloadJson() == null || row.payloadJson().isBlank()) {
            throw IntegrationErrors.replayInvalid("死信缺少 payload，无法重放");
        }
        switch (row.source()) {
            case "WEBHOOK" -> replayWebhook(row);
            case "SYNC" -> replaySync(row);
            case "EVENT" -> replayEvent(row);
            default -> throw IntegrationErrors.replayInvalid("不支持的死信来源：" + row.source());
        }
        repository.markReplayed(tenantId, deadLetterId, Instant.now());
        audit("connector.deadletter.replay", deadLetterId,
                "source=" + row.source() + ",refId=" + row.refId());
        return repository.find(tenantId, deadLetterId).orElseThrow();
    }

    /**
     * 处理相关数据，入参依次为死信信件、变更原因。
     *
     * @param deadLetterId 死信信件
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public DeadLetterRepository.DeadLetterRow discard(String deadLetterId, String reason) {
        String tenantId = TenantContext.requireTenantId();
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("丢弃死信必须填写原因");
        }
        if (reason.length() > 500) {
            throw ApiException.badRequest("原因长度不能超过 500");
        }
        DeadLetterRepository.DeadLetterRow row = repository.find(tenantId, deadLetterId)
                .orElseThrow(() -> ApiException.notFound(
                        "死信不存在：" + deadLetterId));
        if (!"OPEN".equals(row.status())) {
            throw IntegrationErrors.replayRejected("死信已处置：" + row.status());
        }
        repository.markDiscarded(tenantId, deadLetterId);
        audit("connector.deadletter.discard", deadLetterId,
                "source=" + row.source() + ",reason=" + reason);
        return repository.find(tenantId, deadLetterId).orElseThrow();
    }

    private void replayWebhook(DeadLetterRepository.DeadLetterRow row) {
        WebhookRepository.DeliveryRow delivery = webhookRepository
                .findDelivery(row.tenantId(), row.refId())
                .orElseThrow(() -> IntegrationErrors.replayInvalid(
                        "对应投递不存在：" + row.refId()));
        webhookRepository.resetForReplay(row.tenantId(), delivery.deliveryId());
    }

    private void replaySync(DeadLetterRepository.DeadLetterRow row) {
        Map<String, Object> payload = json.readMap(row.payloadJson());
        String instanceId = string(payload.get("instanceId"));
        String objectCode = string(payload.get("objectCode"));
        String externalId = string(payload.get("externalId"));
        if (instanceId == null || objectCode == null || externalId == null
                || !(payload.get("mapped") instanceof Map<?, ?> mapped)) {
            throw IntegrationErrors.replayInvalid("同步死信 payload 结构不完整");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> target = (Map<String, Object>) mapped;
        int version = payload.get("version") instanceof Number number
                ? number.intValue() : 1;
        String targetJson = json.canonical(target);
        recordRepository.upsert(row.tenantId(), instanceId, objectCode, externalId, version,
                Hashing.sha256(targetJson), targetJson, false, "REPLAY",
                Instant.now(), row.refId());
    }

    private void replayEvent(DeadLetterRepository.DeadLetterRow row) {
        Map<String, Object> payload = json.readMap(row.payloadJson());
        String topic = string(payload.get("topic"));
        String eventType = string(payload.get("eventType"));
        if (topic == null || eventType == null) {
            throw IntegrationErrors.replayInvalid("事件死信 payload 结构不完整");
        }
        Object body = payload.get("payload");
        @SuppressWarnings("unchecked")
        Map<String, Object> eventPayload = body instanceof Map<?, ?> map
                ? (Map<String, Object>) map : Map.of();
        eventPublisher.publish(topic, eventType, eventPayload);
    }

    private static String string(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    private void audit(String action, String objectId, String detail) {
        auditClient.record(AuditEvent.of(action, "dead_letter", objectId, "SUCCESS", detail));
    }
}
