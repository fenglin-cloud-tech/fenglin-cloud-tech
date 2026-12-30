package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 固定资产通用校验与工具方法：租户上下文、金额精度、日期与期间解析、状态与折旧方法枚举。
 */
final class EamSupport {

    static final BigDecimal ZERO = new BigDecimal("0.00");
    static final String CURRENCY = "CNY";

    static final String METHOD_STRAIGHT_LINE = "STRAIGHT_LINE";
    static final String METHOD_DOUBLE_DECLINING = "DOUBLE_DECLINING";

    static final Set<String> METHODS = Set.of(METHOD_STRAIGHT_LINE, METHOD_DOUBLE_DECLINING);
    static final Set<String> ASSET_STATUSES = Set.of("IDLE", "IN_USE", "BORROWED", "REPAIRING",
            "DISPOSED", "LOST");
    static final Set<String> DISPOSE_TYPES = Set.of("SCRAP", "SALE", "TRANSFER_OUT");
    static final Set<String> INVENTORY_RESULTS = Set.of("PENDING", "FOUND", "MISSING", "SURPLUS");

    private EamSupport() {
    }

    static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return tenantId;
    }

    static String operatorId() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? "system" : userId;
    }

    static String operatorName() {
        String name = TenantContext.userName();
        if (name != null && !name.isBlank()) {
            return name;
        }
        return operatorId();
    }

    static String id(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    static BigDecimal money(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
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

    static LocalDate date(String value, String field, LocalDate fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM-dd 格式：" + value);
        }
    }

    static YearMonth period(String value) {
        String trimmed = requireText(value, "折旧期间");
        try {
            return YearMonth.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("折旧期间必须为 yyyy-MM 格式：" + value);
        }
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

    static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    static String methodLabel(String method) {
        return METHOD_DOUBLE_DECLINING.equals(method) ? "双倍余额递减法" : "直线法";
    }

    static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "IDLE" -> "在库";
            case "IN_USE" -> "在用";
            case "BORROWED" -> "借出";
            case "REPAIRING" -> "维修中";
            case "DISPOSED" -> "已处置";
            case "LOST" -> "盘亏待处置";
            default -> status;
        };
    }

    static String eventLabel(String eventType) {
        return switch (eventType == null ? "" : eventType) {
            case "PURCHASE" -> "购置入账";
            case "ISSUE" -> "领用";
            case "RETURN" -> "退库";
            case "TRANSFER" -> "调拨";
            case "BORROW" -> "借用";
            case "GIVE_BACK" -> "归还";
            case "REPAIR_START" -> "送修";
            case "REPAIR_FINISH" -> "维修完成";
            case "DISPOSE" -> "报废处置";
            case "INVENTORY_GAIN" -> "盘盈入账";
            case "INVENTORY_LOSS" -> "盘亏核销";
            default -> eventType;
        };
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }
}
