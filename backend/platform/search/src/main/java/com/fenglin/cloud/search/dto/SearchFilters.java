package com.fenglin.cloud.search.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 搜索过滤表达式：只允许对象注册表白名单内的字段，未知字段直接 400（FL150101），
 * 避免把任意 JSON 透传成 SQL 条件或高基数聚合。
 */
public record SearchFilters(List<String> status, String ownerId, List<String> tags,
                            Instant dateFrom, Instant dateTo, BigDecimal amountMin,
                            BigDecimal amountMax, String unitCode, String orgId, String appId) {

    private static final Set<String> ALLOWED = Set.of("status", "ownerId", "tags", "dateFrom",
            "dateTo", "amountMin", "amountMax", "unitCode", "orgId", "appId");

    public static final SearchFilters EMPTY =
            new SearchFilters(List.of(), null, List.of(), null, null, null, null, null, null, null);

    /**
     * 解析相关数据，入参依次为mapper 入参、JSON。
     *
     * @param mapper mapper 入参
     *
     * @param json JSON
     *
     * @return 相关数据
     */
    public static SearchFilters parse(ObjectMapper mapper, String json) {
        if (json == null || json.isBlank()) {
            return EMPTY;
        }
        JsonNode node;
        try {
            node = mapper.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new ApiException("FL150101", "filters 不是合法 JSON", HttpStatus.BAD_REQUEST);
        }
        if (!node.isObject()) {
            throw new ApiException("FL150101", "filters 必须为 JSON 对象", HttpStatus.BAD_REQUEST);
        }
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!ALLOWED.contains(name)) {
                throw new ApiException("FL150101", "不支持的过滤字段：" + name,
                        HttpStatus.BAD_REQUEST);
            }
        }
        return new SearchFilters(
                strings(node.get("status")),
                text(node.get("ownerId")),
                strings(node.get("tags")),
                instant(node.get("dateFrom"), false),
                instant(node.get("dateTo"), true),
                decimal(node.get("amountMin")),
                decimal(node.get("amountMax")),
                text(node.get("unitCode")),
                text(node.get("orgId")),
                text(node.get("appId")));
    }

    private static List<String> strings(JsonNode node) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(item -> {
                if (item.isTextual() && !item.asText().isBlank()) {
                    values.add(item.asText().trim());
                }
            });
        } else if (node.isTextual() && !node.asText().isBlank()) {
            for (String part : node.asText().split(",")) {
                if (!part.isBlank()) {
                    values.add(part.trim());
                }
            }
        } else {
            throw new ApiException("FL150101", "过滤字段取值必须为字符串数组",
                    HttpStatus.BAD_REQUEST);
        }
        return List.copyOf(values);
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw new ApiException("FL150101", "过滤字段取值必须为字符串",
                    HttpStatus.BAD_REQUEST);
        }
        String value = node.asText().trim();
        return value.isEmpty() ? null : value;
    }

    private static BigDecimal decimal(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        try {
            return node.isNumber() ? node.decimalValue() : new BigDecimal(node.asText());
        } catch (RuntimeException ex) {
            throw new ApiException("FL150101", "金额过滤值非法", HttpStatus.BAD_REQUEST);
        }
    }

    private static Instant instant(JsonNode node, boolean endOfDay) {
        String value = text(node);
        if (value == null) {
            return null;
        }
        try {
            if (value.length() == 10) {
                LocalDate date = LocalDate.parse(value);
                return endOfDay
                        ? date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusMillis(1)
                        : date.atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            return Instant.parse(value);
        } catch (RuntimeException ex) {
            throw new ApiException("FL150101", "日期过滤值非法：" + value,
                    HttpStatus.BAD_REQUEST);
        }
    }
}
