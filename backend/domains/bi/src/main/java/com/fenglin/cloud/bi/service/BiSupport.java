package com.fenglin.cloud.bi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 数据域通用工具：租户上下文、ID 生成、枚举校验、分页、时间与 CSV 文本处理。
 */
public final class BiSupport {

    static final Set<String> DATASET_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> SYNC_MODES = Set.of("ETL", "SYNC", "API");
    static final Set<String> FIELD_ROLES = Set.of("DIMENSION", "MEASURE");
    static final Set<String> FIELD_DATA_TYPES =
            Set.of("STRING", "NUMBER", "DECIMAL", "DATE", "DATETIME", "BOOLEAN");
    static final Set<String> AGGREGATIONS =
            Set.of("SUM", "AVG", "COUNT", "COUNT_DISTINCT", "MIN", "MAX");
    static final Set<String> FILTER_OPERATORS =
            Set.of("EQ", "NE", "GT", "GTE", "LT", "LTE", "IN", "NOT_IN", "LIKE", "BETWEEN");
    static final Set<String> SORT_DIRECTIONS = Set.of("ASC", "DESC");
    static final Set<String> REPORT_STATUSES = Set.of("DRAFT", "SAVED", "ARCHIVED");
    static final Set<String> SCHEDULE_FREQUENCIES = Set.of("DAILY", "WEEKLY", "MONTHLY");
    static final Set<String> SCHEDULE_STATUSES = Set.of("ACTIVE", "PAUSED", "CANCELLED");
    static final Set<String> DASHBOARD_STATUSES = Set.of("DRAFT", "PUBLISHED", "ARCHIVED");
    static final Set<String> WIDGET_TYPES = Set.of("KPI", "LINE", "BAR", "PIE", "TABLE");
    static final Set<String> METRIC_TYPES = Set.of("ATOMIC", "DERIVED", "COMPOSITE");
    static final Set<String> METRIC_STATUSES = Set.of("DRAFT", "ACTIVE", "DEPRECATED");
    static final Set<String> ASSET_TYPES = Set.of("TABLE", "FIELD");
    static final Set<String> SENSITIVITIES = Set.of("PUBLIC", "INTERNAL", "SENSITIVE");
    static final Set<String> QUALITY_RULE_TYPES =
            Set.of("NOT_NULL", "UNIQUE", "RANGE", "REGEX", "FRESHNESS");
    static final Set<String> QUALITY_RESULTS = Set.of("PASS", "FAIL");
    static final Set<String> LINEAGE_UPSTREAM_TYPES = Set.of("METRIC", "DATASET", "ASSET");

    static final int MAX_QUERY_LIMIT = 1000;

    private BiSupport() {
    }

    static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return tenantId;
    }

    public static String operatorId() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? "system" : userId;
    }

    static String operatorName() {
        String name = TenantContext.userName();
        return name == null || name.isBlank() ? operatorId() : name;
    }

    public static String id(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static String requireText(String value, String field) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return trimmed;
    }

    static String enumValue(String value, Set<String> allowed, String field, String fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            if (fallback == null) {
                throw ApiException.badRequest(field + "不能为空");
            }
            return fallback;
        }
        String resolved = trimmed.toUpperCase();
        if (!allowed.contains(resolved)) {
            throw ApiException.badRequest(field + " 取值非法：" + value);
        }
        return resolved;
    }

    static String optionalEnumValue(String value, Set<String> allowed, String field) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : enumValue(trimmed, allowed, field, null);
    }

    static int intValue(Integer value, int fallback, String field, int min, int max) {
        int resolved = value == null ? fallback : value;
        if (resolved < min || resolved > max) {
            throw ApiException.badRequest(field + " 取值范围为 " + min + "-" + max);
        }
        return resolved;
    }

    static int page(String value) {
        int page = parseInt(value, 1, "page");
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        return page;
    }

    static int size(String value) {
        int size = parseInt(value, 20, "size");
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 取值范围为 1-100");
        }
        return size;
    }

    private static int parseInt(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 必须为整数：" + value);
        }
    }

    static Instant instant(String value, String field, Instant fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 ISO-8601 时间：" + value);
        }
    }

    public static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    public static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 列出相关数据。
     *
     * @param value value 入参
     * @return 处理结果
     */
    public static List<String> splitCsv(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> items = new ArrayList<>();
        for (String item : value.split(",")) {
            String trimmed = item.trim();
            if (!trimmed.isEmpty()) {
                /**
                 * 处理相关数据。
                 */
                items.add(trimmed);
            }
        }
        return items;
    }

    /**
     * 处理相关数据。
     *
     * @param values values 入参
     * @return 处理结果
     */
    public static String joinCsv(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return String.join(",", values);
    }

    static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }

    static String safeFileName(String name, String fallback) {
        String base = trimToNull(name);
        if (base == null) {
            base = fallback;
        }
        String cleaned = base.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        return cleaned.isBlank() ? fallback : cleaned;
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }
}
