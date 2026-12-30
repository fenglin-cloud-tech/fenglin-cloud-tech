package com.fenglin.cloud.bi.event;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.bi.dao.BiRepository;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;

/**
 * 数据域事件消费：把指标口径变更投影到指标目录读模型。
 * 通过 (consumer, event_id) 与投影表主键双重幂等，重复投递不会重复写入。
 */
@Service
public class BiEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BiEventConsumer.class);

    public static final String CONSUMER = "bi-metric-projection";

    private final BiRepository repository;
    private final IdempotentEventHandler idempotentEventHandler;
    private final ObjectMapper objectMapper;

    public BiEventConsumer(BiRepository repository, IdempotentEventHandler idempotentEventHandler,
                           ObjectMapper objectMapper) {
        this.repository = repository;
        this.idempotentEventHandler = idempotentEventHandler;
        this.objectMapper = objectMapper;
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
        String eventType = envelope.eventType() == null || envelope.eventType().isBlank()
                ? topic : envelope.eventType();
        boolean handled = false;
        if (BiTopics.METRIC_CHANGED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> onMetricChanged(envelope, payload));
        } else {
            log.debug("忽略非数据域关心的事件：{}", eventType);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        result.put("duplicated", !handled);
        return result;
    }

    private void onMetricChanged(EventEnvelope envelope, Map<String, Object> payload) {
        if (repository.projectionExists(envelope.eventId())) {
            return;
        }
        String tenantId = TenantContext.requireTenantId();
        String metricId = text(payload.get("metricId"));
        String metricCode = text(payload.get("metricCode"));
        if (metricId.isBlank() || metricCode.isBlank()) {
            throw new IllegalArgumentException("指标变更事件缺少 metricId/metricCode");
        }
        int version = payload.get("version") instanceof Number number ? number.intValue() : 1;
        repository.insertProjection(envelope.eventId(), tenantId, metricId, metricCode, version,
                envelope.occurredAt() == null ? Instant.now() : envelope.occurredAt());
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
