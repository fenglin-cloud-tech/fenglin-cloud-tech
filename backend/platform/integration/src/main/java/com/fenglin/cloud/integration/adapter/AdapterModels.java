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

    public record FetchRequest(String instanceId, String endpoint, String authType,
                               Map<String, Object> credential, String objectCode,
                               String watermark, String lastExternalId, int pageSize, int offset,
                               String timezone, int rateLimitPerSecond) {
    }

    public record SendRequest(String instanceId, String endpoint, String authType,
                              Map<String, Object> credential, String objectCode,
                              Map<String, Object> payload, String sourceEventId,
                              String timezone) {
    }

    public record ProbeRequest(String instanceId, String endpoint, String authType,
                               Map<String, Object> credential, String objectCode,
                               String timezone) {
    }

    public record ProbeResult(boolean ok, int latencyMs, String message, int sampleCount) {
    }

    public record RemoteRecord(String externalId, Instant updatedAt, int version,
                               String origin, String sourceEventId, Map<String, Object> data) {
        public boolean internalOrigin() {
            return "FL_INTERNAL".equalsIgnoreCase(origin);
        }
    }

    public record FetchPage(List<RemoteRecord> records, int nextOffset, boolean hasMore) {
    }
}
