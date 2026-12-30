package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 财务会计域内部工具：租户上下文、金额精度、日期与分页参数解析。
 */
public final class FinSupport {

    static final String DEFAULT_CURRENCY = "CNY";
    static final String SYSTEM_ACTOR = "system";
    public static final BigDecimal ZERO = new BigDecimal("0.0000");
    static final Set<String> DIMENSION_TYPES =
            Set.of("LEGAL_ENTITY", "DEPARTMENT", "COST_CENTER", "PROJECT");

    private FinSupport() {
    }

    /**
     * 校验并返回相关数据。
     * @return 处理结果
     */
    public static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return tenantId;
    }

    static String operatorId() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? SYSTEM_ACTOR : userId;
    }

    static String operatorName() {
        String name = TenantContext.userName();
        return name == null || name.isBlank() ? operatorId() : name;
    }

    static String id(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    public static BigDecimal money(BigDecimal value) {
        return value == null ? ZERO : value.setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal sum(BigDecimal first, BigDecimal second) {
        return money((first == null ? ZERO : first).add(second == null ? ZERO : second));
    }

    static LocalDate date(String value, String field) {
        if (value == null || value.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM-dd 格式：" + value);
        }
    }

    /**
     * 处理相关数据。
     *
     * @param value value 入参
     * @param fallback fallback 入参
     * @param field field 入参
     * @return 处理结果
     */
    public static int intValue(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 必须为整数：" + value);
        }
    }

    static int page(String value) {
        int page = intValue(value, 1, "page");
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        return page;
    }

    static int size(String value) {
        int size = intValue(value, 20, "size");
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 取值范围为 1-100");
        }
        return size;
    }

    static List<String> dimensions(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    /**
     * 规范化辅助核算维度：去重、转大写并按会计科目要求排序输出，非法维度直接拒绝。
     */
    static List<String> normalizeDimensions(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String code = value.trim().toUpperCase();
            if (!DIMENSION_TYPES.contains(code)) {
                throw ApiException.badRequest("不支持的辅助核算维度：" + value);
            }
            normalized.add(code);
        }
        List<String> ordered = new ArrayList<>(normalized);
        ordered.sort(String::compareTo);
        return ordered;
    }

    static String dimensionsCsv(List<String> dimensions) {
        return dimensions.isEmpty() ? null : String.join(",", dimensions);
    }

    static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    public static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    public static String nullableText(Object value) {
        String text = text(value);
        return text.isBlank() ? null : text;
    }

    /**
     * 处理相关数据。
     *
     * @param value value 入参
     * @param field field 入参
     * @return 处理结果
     */
    public static BigDecimal decimal(Object value, String field) {
        if (value == null) {
            throw ApiException.badRequest(field + " 不能为空");
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 必须为数字：" + value);
        }
    }

    static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
