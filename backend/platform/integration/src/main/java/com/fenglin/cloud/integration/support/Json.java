package com.fenglin.cloud.integration.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JSON 读写与规范化：规范化用于 checksum / payloadHash / 内容哈希，
 * 保证同一逻辑内容在不同字段顺序下得到相同摘要。
 */
@Component
public class Json {

    private final ObjectMapper mapper;
    private final ObjectMapper canonicalMapper;

    public Json(ObjectMapper mapper) {
        this.mapper = mapper;
        this.canonicalMapper = mapper.copy()
                .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    }

    public String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    public String canonical(Object value) {
        try {
            return canonicalMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 规范化失败", ex);
        }
    }

    public JsonNode read(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("JSON 解析失败", ex);
        }
    }

    public JsonNode readOrNull(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return mapper.readValue(json, LinkedHashMap.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("JSON 解析失败", ex);
        }
    }

    public ObjectMapper mapper() {
        return mapper;
    }
}
