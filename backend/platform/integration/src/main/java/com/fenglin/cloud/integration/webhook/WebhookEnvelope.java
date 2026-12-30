package com.fenglin.cloud.integration.webhook;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对外 Webhook 事件信封（contracts/connector-webhook-event.schema.json，CloudEvents 1.0 + fl 扩展）。
 */
public final class WebhookEnvelope {

    private WebhookEnvelope() {
    }

    public static Map<String, Object> build(String eventId, String tenantId, String instanceId,
                                            String connectorCode, String objectCode,
                                            String externalId, String event, int version,
                                            Instant occurredAt, Integer mappingVersion,
                                            String origin, List<String> changedFields,
                                            Map<String, Object> payload) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("specversion", "1.0");
        envelope.put("id", eventId);
        envelope.put("source", "fl.integration/" + instanceId);
        envelope.put("type", "fl.integration." + objectCode + "." + event.replace('.', '_') + ".v1");
        envelope.put("subject", objectCode + "/" + externalId);
        envelope.put("time", occurredAt.toString());
        envelope.put("tenantId", tenantId);
        envelope.put("datacontenttype", "application/json");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("instanceId", instanceId);
        data.put("connectorCode", connectorCode);
        data.put("objectCode", objectCode);
        data.put("externalId", externalId);
        data.put("operation", operation(event));
        data.put("version", Math.max(1, version));
        data.put("occurredAt", occurredAt.toString());
        if (mappingVersion != null && mappingVersion > 0) {
            data.put("mappingVersion", mappingVersion);
        }
        data.put("origin", origin == null ? "EXTERNAL" : origin);
        if (changedFields != null && !changedFields.isEmpty()) {
            data.put("changedFields", changedFields);
        }
        data.put("payload", payload == null ? Map.of() : payload);
        envelope.put("data", data);
        return envelope;
    }

    /**
     * 处理相关数据，入参依次为事件。
     *
     * @param event 事件
     *
     * @return 相关数据
     */
    public static String operation(String event) {
        return switch (event) {
            case "created" -> "CREATED";
            case "updated" -> "UPDATED";
            case "deleted" -> "DELETED";
            case "sync.failed" -> "SYNC_FAILED";
            case "sync.succeeded" -> "SYNC_SUCCEEDED";
            default -> event.toUpperCase().replace('.', '_');
        };
    }
}
