package com.fenglin.search.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.search.config.SearchEmbeddingProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI-16：读写云智侧既有 {@code ai_vector_index_meta}，维护增量游标与对账结果。
 * search-service 不直连云智库，统一走 intelligence-service 内部接口。
 */
@Component
public class VectorIndexMetaClient {

    private final RestClient restClient = RestClient.create();
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final SearchEmbeddingProperties embeddingProperties;

    public VectorIndexMetaClient(ObjectMapper objectMapper,
                                 SearchEmbeddingProperties embeddingProperties,
                                 @Value("${fenglin.search.intelligence-export-url:http://localhost:18102}") String baseUrl) {
        this.objectMapper = objectMapper;
        this.embeddingProperties = embeddingProperties;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** 读取当前增量游标；无元数据行时返回空游标。 */
    public Cursor cursor(long tenantId, String collectionName) {
        Map<String, Object> data = get(tenantId, collectionName);
        if (data == null) {
            return Cursor.EMPTY;
        }
        Map<String, Object> params = asMap(data.get("index_params"));
        Object updatedAt = params.get("cursor_updated_at");
        return new Cursor(updatedAt == null ? null : String.valueOf(updatedAt),
                parseLong(params.get("cursor_id")));
    }

    /** 平台统一将 Long 序列化为字符串，游标 id 需兼容数字与字符串两种形态。 */
    private long parseLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> get(long tenantId, String collectionName) {
        Map<String, Object> body = restClient.get()
                .uri(baseUrl + "/internal/vector-index-meta?collection_name=" + collectionName)
                .header("X-Tenant-Id", String.valueOf(tenantId))
                .header("X-Client-Type", "SYSTEM")
                .retrieve()
                .body(Map.class);
        Object data = body == null ? null : body.get("data");
        return data instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    /** 写入索引版本信息；index_params 由 intelligence 侧与既有值合并，不会覆盖未提交的游标字段。 */
    public void upsert(long tenantId, String collectionName, long vectorCount, String status,
                       Map<String, Object> indexParams) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("collection_name", collectionName);
        body.put("host_product", "intelligence");
        body.put("embedding_model", embeddingProperties.getModel());
        body.put("dimension", embeddingProperties.getDimensions());
        body.put("vector_count", vectorCount);
        body.put("status", status);
        body.put("index_params", indexParams == null ? Map.of() : indexParams);
        restClient.post()
                .uri(baseUrl + "/internal/vector-index-meta")
                .header("X-Tenant-Id", String.valueOf(tenantId))
                .header("X-Client-Type", "SYSTEM")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return objectMapper.readValue(text, Map.class);
            } catch (Exception ignored) {
                return Map.of();
            }
        }
        return Map.of();
    }

    /** (updated_at, id) 复合游标。 */
    public record Cursor(String updatedAt, long id) {
        public static final Cursor EMPTY = new Cursor(null, 0L);

        public boolean present() {
            return updatedAt != null && !updatedAt.isBlank();
        }
    }
}
