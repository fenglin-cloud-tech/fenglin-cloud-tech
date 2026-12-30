package com.fenglin.cloud.integration.mapping;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.support.Json;

/**
 * lookup 映射函数的主数据查表（租户内隔离，缓存 5 分钟，设计 02 §5.2）。
 */
@Repository
public class LookupRepository {

    private static final long CACHE_TTL_MILLIS = 5 * 60 * 1000L;

    private final JdbcTemplate jdbc;
    private final Json json;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public LookupRepository(JdbcTemplate jdbc, Json json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * 处理相关数据，入参依次为租户标识、dataset 入参、密钥。
     *
     * @param tenantId 租户标识
     *
     * @param dataset dataset 入参
     *
     * @param keyValue 密钥
     *
     * @return 相关数据
     */
    public Map<String, Object> row(String tenantId, String dataset, String keyValue) {
        String cacheKey = tenantId + "|" + dataset + "|" + keyValue;
        Cached cached = cache.get(cacheKey);
        if (cached != null && !cached.expired()) {
            return cached.value();
        }
        Map<String, Object> value = jdbc.query("""
                        SELECT value_json FROM connector_lookup_dataset
                         WHERE tenant_id = ? AND dataset_code = ? AND key_value = ?
                        """,
                (rs, i) -> rs.getString("value_json"), tenantId, dataset, keyValue)
                .stream().findFirst()
                .map(this::parse)
                .orElse(Map.of());
        cache.put(cacheKey, new Cached(value, System.currentTimeMillis()));
        return value;
    }

    /**
     * 处理相关数据。
     */
    public void invalidate() {
        cache.clear();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parse(String value) {
        try {
            return json.mapper().readValue(value, LinkedHashMap.class);
        } catch (JsonProcessingException ex) {
            return Map.of();
        }
    }

    private record Cached(Map<String, Object> value, long loadedAt) {
        boolean expired() {
            return System.currentTimeMillis() - loadedAt > CACHE_TTL_MILLIS;
        }
    }
}
