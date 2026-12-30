package com.fenglin.cloud.tenant.suite;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/**
 * 套件清单 JSON 规范化与 SHA-256 校验和。
 *
 * <p>规范化规则：对象键按字典序、数组保持顺序、去除 null，保证同一清单在不同 JVM /
 * 不同内容包加载顺序下 checksum 一致（设计 01 §2.3 校验规则 7）。</p>
 */
public final class SuiteJson {

    public static final ObjectMapper MAPPER = new ObjectMapper()
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);

    private SuiteJson() {
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String canonical(Object value) {
        try {
            return MAPPER.writeValueAsString(normalize(value));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("套件清单序列化失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("计算套件 checksum 失败", ex);
        }
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    public static String requestHash(Object request) {
        return sha256(canonical(request));
    }

    /**
     * 归一化相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    @SuppressWarnings("unchecked")
    public static Object normalize(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sorted = new TreeMap<>();
            map.forEach((key, item) -> {
                if (item != null) {
                    sorted.put(String.valueOf(key), normalize(item));
                }
            });
            return sorted;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> items = new ArrayList<>();
            iterable.forEach(item -> items.add(normalize(item)));
            return items;
        }
        return value;
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static Map<String, Object> sortedMap(Object value) {
        Object normalized = normalize(value);
        if (normalized instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        Map<String, Object> wrapper = new LinkedHashMap<>();
        wrapper.put("value", normalized);
        return wrapper;
    }
}
