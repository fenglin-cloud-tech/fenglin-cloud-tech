package com.fenglin.cloud.billing.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/**
 * 计费 JSON 与摘要工具：金额不参与浮点运算，幂等哈希使用规范化请求 JSON。
 */
@Component
public class BillingJson {

    private final ObjectMapper objectMapper;

    public BillingJson(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 处理相关数据，入参依次为JSON。
     *
     * @param json JSON
     *
     * @return 相关数据
     */
    public Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("计费 JSON 解析失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为JSON。
     *
     * @param json JSON
     *
     * @return 相关数据
     */
    public Map<String, String> readStringMap(String json) {
        Map<String, String> result = new LinkedHashMap<>();
        readMap(json).forEach((key, value) -> result.put(key, value == null ? null : String.valueOf(value)));
        return result;
    }

    /**
     * 处理相关数据，入参依次为JSON。
     *
     * @param json JSON
     *
     * @return 相关数据
     */
    public List<Map<String, Object>> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Map<String, Object>> result = objectMapper.readValue(json,
                    new TypeReference<List<Map<String, Object>>>() {
                    });
            return result;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("计费 JSON 解析失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("计费 JSON 序列化失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为JSON、类型。
     *
     * @param json JSON
     *
     * @param type 类型
     *
     * @return 相关数据
     */
    public <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("计费响应回放失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(
                    digest.digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }
}
