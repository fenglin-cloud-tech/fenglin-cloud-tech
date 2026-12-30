package com.fenglin.cloud.search.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
import com.fenglin.cloud.search.dao.SearchRepository;
import com.fenglin.cloud.search.dto.SearchDocumentRecord;
import com.fenglin.cloud.search.service.SearchIndexService;

/**
 * 事件驱动索引：消费 {@code fl.{domain}.{aggregate}.created|updated|deleted.v1}。
 *
 * <p>幂等由两层保证：消费位点按 (consumer, eventId) 去重；文档按 docId + version 外部版本控制，
 * 重复/乱序事件不会产生脏数据。删除写墓碑，查询默认过滤 {@code deleted=false}。</p>
 */
@Service
public class SearchIndexEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(SearchIndexEventConsumer.class);
    static final String CONSUMER = "fl.search.indexer";

    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;
    private final SearchIndexService indexService;
    private final SearchRepository repository;

    public SearchIndexEventConsumer(ObjectMapper objectMapper,
                                    IdempotentEventHandler idempotentEventHandler,
                                    SearchIndexService indexService, SearchRepository repository) {
        this.objectMapper = objectMapper;
        this.idempotentEventHandler = idempotentEventHandler;
        this.indexService = indexService;
        this.repository = repository;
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
        String contextTenant = TenantContext.tenantId();
        String tenantId = envelope.tenantId() == null || envelope.tenantId().isBlank()
                ? contextTenant : envelope.tenantId();
        if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(tenantId)) {
            throw ApiException.forbidden("事件租户与请求租户不一致");
        }
        String eventType = envelope.eventType() == null || envelope.eventType().isBlank()
                ? topic : envelope.eventType();
        boolean handled;
        String reason = "APPLIED";
        if (isAclInvalidation(eventType)) {
            // 权限/订阅变更：本期 ACL 由网关注入且不落本地缓存，保留事件钩子供后续缓存实现
            handled = true;
            reason = "ACL_INVALIDATED";
        } else if (isDocumentEvent(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> apply(eventType, tenantId, envelope, payload));
            if (!handled) {
                reason = "DUPLICATED";
            }
        } else {
            handled = false;
            reason = "IGNORED";
            log.debug("忽略非索引事件：{}", eventType);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        result.put("duplicated", "DUPLICATED".equals(reason));
        result.put("reason", reason);
        return result;
    }

    private void apply(String eventType, String tenantId, EventEnvelope envelope,
                       Map<String, Object> payload) {
        String type = text(payload.get("type"), payload.get("objectType"));
        String rawDocId = text(payload.get("docId"), payload.get("documentId"),
                payload.get("id"), payload.get("businessId"));
        if (type.isBlank() && rawDocId.contains(":")) {
            type = rawDocId.substring(0, rawDocId.indexOf(':'));
        }
        if (type.isBlank() || rawDocId.isBlank()) {
            log.warn("索引事件缺少 type/docId，跳过：eventId={}, type={}, docId={}",
                    envelope.eventId(), type, rawDocId);
            return;
        }
        String docId = rawDocId.contains(":") ? rawDocId : type + ":" + rawDocId;
        if (repository.findIndexDef(type).isEmpty()) {
            log.warn("索引事件对象类型未注册，跳过：type={}, eventId={}", type, envelope.eventId());
            return;
        }
        long version = longValue(payload.get("version"), 1);
        if (eventType.contains(".deleted")) {
            SearchIndexService.Outcome outcome = indexService.delete(tenantId, docId, type, version);
            if (outcome.stale()) {
                log.info("丢弃旧版本删除事件：docId={}, version={}, 当前={}", docId, version,
                        outcome.version());
            }
            return;
        }
        SearchDocumentRecord doc = toDocument(tenantId, type, docId, envelope, payload);
        boolean partial = eventType.contains(".updated");
        SearchIndexService.Outcome outcome = indexService.upsert(doc, partial);
        if (outcome.stale()) {
            log.info("丢弃旧版本索引事件：docId={}, version={}, 当前={}", docId, version,
                    outcome.version());
        }
    }

    private SearchDocumentRecord toDocument(String tenantId, String type, String docId,
                                            EventEnvelope envelope, Map<String, Object> payload) {
        Instant updatedAt = instant(payload.get("updatedAt"), envelope.occurredAt());
        Instant createdAt = instant(payload.get("createdAt"), null);
        String appId = text(payload.get("appId"));
        String url = text(payload.get("url"), payload.get("link"), payload.get("route"));
        if (url.isBlank()) {
            url = "/search?docId=" + docId;
        }
        return new SearchDocumentRecord(
                tenantId,
                docId,
                type,
                text(payload.get("indexFamily")),
                appId,
                text(payload.get("appName")),
                text(payload.get("unitCode")),
                text(payload.get("permissionCode")),
                text(payload.get("ownerId")),
                text(payload.get("orgId")),
                text(payload.get("orgPath")),
                text(payload.get("status")),
                list(payload.get("tags")),
                text(payload.get("title"), payload.get("name"), payload.get("subject"), docId),
                text(payload.get("summary")),
                text(payload.get("body"), payload.get("content"), payload.get("description")),
                list(payload.get("keywords")),
                url,
                decimal(payload.get("amount")),
                text(payload.get("currency")),
                longValue(payload.get("version"), 1),
                updatedAt == null ? Instant.now() : updatedAt,
                createdAt,
                false,
                false,
                text(payload.get("extra")));
    }

    private static boolean isDocumentEvent(String eventType) {
        if (eventType.startsWith("fl.integration.record.changed")) {
            return true;
        }
        return eventType.endsWith(".created.v1") || eventType.endsWith(".updated.v1")
                || eventType.endsWith(".deleted.v1")
                || eventType.contains(".created") || eventType.contains(".updated")
                || eventType.contains(".deleted");
    }

    private static boolean isAclInvalidation(String eventType) {
        return eventType.startsWith("fl.tenant.suite.installed")
                || eventType.startsWith("fl.tenant.config.changed")
                || eventType.startsWith("fl.tenant.entitlement.changed")
                || eventType.startsWith("fl.authz.role.changed");
    }

    private static String text(Object... values) {
        for (Object value : values) {
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value).trim();
            }
        }
        return "";
    }

    private static List<String> list(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> items) {
            List<String> result = new ArrayList<>();
            for (Object item : items) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    result.add(String.valueOf(item).trim());
                }
            }
            return result;
        }
        List<String> result = new ArrayList<>();
        for (String part : String.valueOf(value).split(",")) {
            if (!part.isBlank()) {
                result.add(part.trim());
            }
        }
        return result;
    }

    private static long longValue(Object value, long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(String.valueOf(value));
            } catch (NumberFormatException ex) {
                // 非数值入参按 fallback 处理
                log.debug("事件字段非数值，使用默认值", ex);
                return fallback;
            }
        }
        return fallback;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return value instanceof Number number ? new BigDecimal(number.toString())
                    : new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Instant instant(Object value, Instant fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Instant.parse(String.valueOf(value));
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
