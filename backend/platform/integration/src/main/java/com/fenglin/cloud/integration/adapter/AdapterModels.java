package com.fenglin.cloud.integration.adapter;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 适配器请求/响应模型（设计 02 §3.1 四种接入形态）。
 */
public final class AdapterModels {

    private AdapterModels() {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record FetchRequest(String instanceId, String endpoint, String authType,
                               Map<String, Object> credential, String objectCode,
                               String watermark, String lastExternalId, int pageSize, int offset,
                               String timezone, int rateLimitPerSecond) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record SendRequest(String instanceId, String endpoint, String authType,
                              Map<String, Object> credential, String objectCode,
                              Map<String, Object> payload, String sourceEventId,
                              String timezone) {
    }

    /**
     * 集成平台请求体，字段与契约 schema 一一对应。
     */
    public record ProbeRequest(String instanceId, String endpoint, String authType,
                               Map<String, Object> credential, String objectCode,
                               String timezone) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record ProbeResult(boolean ok, int latencyMs, String message, int sampleCount) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record RemoteRecord(String externalId, Instant updatedAt, int version,
                               String origin, String sourceEventId, Map<String, Object> data) {
        public boolean internalOrigin() {
            return "FL_INTERNAL".equalsIgnoreCase(origin);
        }
    }

    /**
     * 分页记录，作为集成平台域内部传递的数据载体。
     */
    public record FetchPage(List<RemoteRecord> records, int nextOffset, boolean hasMore) {
    }
}
