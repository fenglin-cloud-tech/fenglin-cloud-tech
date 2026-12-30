package com.fenglin.cloud.eventbus.service;

import java.net.http.HttpClient;
import java.time.Duration;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * 审计事件专用投递：扫描 Outbox 中的事件信封，取出内层 payload（与 AuditEvent 同构）
 * 投递审计中心。事件 id 即审计主键，重复投递由审计端幂等吸收。
 */
public class AuditEventDispatcher {

    private static final Logger log = LoggerFactory.getLogger(AuditEventDispatcher.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public AuditEventDispatcher(String baseUrl, ObjectMapper objectMapper) {
        this(objectMapper, baseUrl == null || baseUrl.isBlank() ? null
                : RestClient.builder()
                        .baseUrl(baseUrl)
                        // 审计端挂起时必须超时返回：默认 RestClient 没有读超时，
                        // 一个悬挂请求会把整条投递线程永久占住（排空停滞的隐性原因之一）。
                        .requestFactory(timeoutFactory(5_000))
                        .build());
    }

    AuditEventDispatcher(ObjectMapper objectMapper, RestClient restClient) {
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    private static JdkClientHttpRequestFactory timeoutFactory(
            long timeoutMillis) {
        Duration timeout = Duration.ofMillis(timeoutMillis);
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return factory;
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param message 消息
     */
    public void deliver(OutboxMessage message) {
        String body;
        try {
            body = auditPayload(message.payload());
        } catch (JsonProcessingException ex) {
            throw new EventDeliveryException("审计事件信封解析失败：eventId=" + message.id(), ex);
        }
        if (restClient == null) {
            log.info("[audit] 本地日志适配器投递审计事件 eventId={} tenant={} payload={}",
                    message.id(), message.tenantId(), body);
            return;
        }
        restClient.post()
                .uri("/api/audit/events")
                .header("X-FL-User", "system")
                .header("X-FL-User-Name", "audit-outbox")
                .header("X-FL-Tenant", message.tenantId() == null ? "" : message.tenantId())
                .header("X-FL-Request-Id", message.id())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    public String auditPayload(String envelopeJson) throws JsonProcessingException {
        JsonNode root = objectMapper.readTree(envelopeJson);
        JsonNode payload = root.path("payload");
        try {
            return objectMapper.writeValueAsString(payload.isMissingNode() ? root : payload);
        } catch (JsonProcessingException ex) {
            throw new EventDeliveryException("审计事件信封序列化失败", ex);
        }
    }
}
