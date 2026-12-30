package com.fenglin.cloud.ai.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 智能应用域通用工具：租户上下文、ID/编号生成、枚举校验、期间运算与数值归一。
 */
public final class AiSupport {

    static final Set<String> TARGET_TYPES = Set.of("SALES", "CASHFLOW");
    static final Set<String> ALGORITHMS =
            Set.of("MOVING_AVERAGE", "EXPONENTIAL_SMOOTHING", "LINEAR_REGRESSION");
    static final Set<String> MODEL_STATUSES = Set.of("ACTIVE", "INACTIVE");

    static final Set<String> SERIES_TYPES =
            Set.of("SALES", "CASHFLOW", "REVENUE", "COST", "INVENTORY", "COLLECTION");
    static final Set<String> SUBJECT_TYPES =
            Set.of("CUSTOMER", "MATERIAL", "REGION", "WAREHOUSE", "TOTAL");
    static final Set<String> ANOMALY_SERIES =
            Set.of("REVENUE", "COST", "INVENTORY", "COLLECTION");

    static final Set<String> RISK_TYPES = Set.of("CHURN", "BUSINESS_ANOMALY");
    static final Set<String> RISK_LEVELS = Set.of("HIGH", "MEDIUM", "LOW");
    static final Set<String> ALERT_STATUSES = Set.of("OPEN", "ACKNOWLEDGED", "CLOSED");

    static final Set<String> DOC_TYPES = Set.of("EXPENSE", "INVOICE", "CONTRACT", "ALL");
    static final Set<String> RULE_TYPES =
            Set.of("LIMIT", "DUPLICATE", "VENDOR", "COMPLIANCE", "EVIDENCE");
    static final Set<String> CASE_STATUSES =
            Set.of("PENDING", "CONFIRMED", "REJECTED", "ESCALATED");
    static final Set<String> DECISIONS = Set.of("CONFIRM", "REJECT", "ESCALATE");

    static final Set<String> CATALOG_CATEGORIES =
            Set.of("METRIC", "FORECAST", "RISK", "REVIEW");
    static final Set<String> QUESTION_CATEGORIES =
            Set.of("METRIC", "FORECAST", "RISK", "REVIEW", "OTHER");
    static final Set<String> ANSWER_STATUSES = Set.of("ANSWERED", "NO_DATA");
    static final Set<String> INTENTS =
            Set.of("FORECAST", "METRIC", "CHURN", "ANOMALY", "REVIEW", "UNKNOWN");

    static final int MAX_PAGE_SIZE = 100;
    static final int MAX_HORIZON = 12;

    private AiSupport() {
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

    /** 业务编号前缀：前缀 + 当前年月（yyyyMM），配合各表计数生成 4 位流水。 */
    static String numberPrefix(String prefix) {
        return prefix + YearMonth.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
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

    static BigDecimal decimalValue(BigDecimal value, BigDecimal fallback, String field,
                                   BigDecimal min, BigDecimal max) {
        BigDecimal resolved = value == null ? fallback : value;
        if (resolved.compareTo(min) < 0 || resolved.compareTo(max) > 0) {
            throw ApiException.badRequest(field + " 取值范围为 " + min.toPlainString() + "-"
                    + max.toPlainString());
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
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw ApiException.badRequest("size 取值范围为 1-" + MAX_PAGE_SIZE);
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

    public static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    static Timestamp now() {
        return Timestamp.from(Instant.now());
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



    static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max) {
        if (value.compareTo(min) < 0) {
            return min;
        }
        return value.compareTo(max) > 0 ? max : value;
    }


    static YearMonth parsePeriod(String period, String field) {
        String trimmed = requireText(period, field);
        try {
            return YearMonth.parse(trimmed.substring(0, 7));
        } catch (RuntimeException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM 期间：" + period);
        }
    }

    static String period(YearMonth month) {
        return month.toString();
    }

    static int monthsBetween(YearMonth from, YearMonth to) {
        return (int) ChronoUnit.MONTHS.between(from, to);
    }

    static List<String> splitCsv(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> items = new ArrayList<>();
        for (String item : value.split(",")) {
            String trimmed = item.trim();
            if (!trimmed.isEmpty()) {
                items.add(trimmed);
            }
        }
        return items;
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }

    static String formatAmount(BigDecimal value) {
        return scale(value).toPlainString();
    }


}
