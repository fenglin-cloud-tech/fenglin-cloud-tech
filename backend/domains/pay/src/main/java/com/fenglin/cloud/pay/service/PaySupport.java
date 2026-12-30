package com.fenglin.cloud.pay.service;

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
 * 薪酬域通用校验与工具方法：租户上下文、金额/比例精度、期间解析、状态与枚举字典。
 */
final class PaySupport {

    static final BigDecimal ZERO = new BigDecimal("0.00");
    static final String DEFAULT_CURRENCY = "CNY";

    /** 中国法定月计薪天数（21.75 天），用于日工资与缺勤扣减。 */
    static final BigDecimal MONTHLY_PAY_DAYS = new BigDecimal("21.75");
    /** 个税基本减除费用（起征点），5000 元/月。 */
    static final BigDecimal BASIC_DEDUCTION = new BigDecimal("5000.00");

    static final String STATUS_DRAFT = "DRAFT";
    static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    static final String STATUS_APPROVED = "APPROVED";
    static final String STATUS_LOCKED = "LOCKED";

    static final Set<String> BATCH_STATUSES = Set.of(STATUS_DRAFT, STATUS_PENDING_APPROVAL,
            STATUS_APPROVED, STATUS_LOCKED);

    static final Set<String> ITEM_TYPES = Set.of("EARNING", "DEDUCTION");
    static final Set<String> ITEM_CATEGORIES = Set.of("BASIC", "ALLOWANCE", "BONUS", "OVERTIME",
            "ATTENDANCE", "OTHER");
    static final Set<String> DEDUCTION_TYPES = Set.of("CHILDREN_EDUCATION",
            "CONTINUING_EDUCATION", "HOUSING_LOAN", "HOUSING_RENT", "ELDERLY_CARE",
            "INFANT_CARE");
    static final Set<String> APPROVAL_DECISIONS = Set.of("APPROVE", "REJECT");

    private PaySupport() {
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

    static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal rate(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : value.setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal sum(BigDecimal first, BigDecimal second) {
        return money((first == null ? ZERO : first).add(second == null ? ZERO : second));
    }

    static BigDecimal multiply(BigDecimal base, BigDecimal rate) {
        return money((base == null ? ZERO : base).multiply(rate == null ? BigDecimal.ZERO : rate));
    }

    static BigDecimal maxZero(BigDecimal value) {
        return value == null || value.signum() < 0 ? ZERO : money(value);
    }

    static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max) {
        BigDecimal resolved = value == null ? ZERO : value;
        if (min != null && resolved.compareTo(min) < 0) {
            resolved = min;
        }
        if (max != null && max.signum() > 0 && resolved.compareTo(max) > 0) {
            resolved = max;
        }
        return resolved;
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

    static YearMonth month(String value, String field) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        try {
            return YearMonth.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM 格式：" + value);
        }
    }

    static YearMonth monthOrNull(String value, String field) {
        return trimToNull(value) == null ? null : month(value, field);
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

    static LocalDate requireDate(String value, String field) {
        LocalDate parsed = date(value, field, null);
        if (parsed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return parsed;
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

    static BigDecimal amount(BigDecimal value, String field, boolean allowNull) {
        if (value == null) {
            if (allowNull) {
                return null;
            }
            throw ApiException.badRequest(field + "不能为空");
        }
        if (value.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return money(value);
    }

    static BigDecimal rateValue(BigDecimal value, String field, BigDecimal fallback) {
        if (value == null) {
            return fallback == null ? BigDecimal.ZERO : rate(fallback);
        }
        if (value.signum() < 0 || value.compareTo(BigDecimal.ONE) > 0) {
            throw ApiException.badRequest(field + " 取值范围为 0-1（如 0.08 表示 8%）");
        }
        return rate(value);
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

    static int intValue(Integer value, int fallback, String field, int min, int max) {
        int resolved = value == null ? fallback : value;
        if (resolved < min || resolved > max) {
            throw ApiException.badRequest(field + " 取值范围为 " + min + "-" + max);
        }
        return resolved;
    }

    static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    static String localDateText(LocalDate date) {
        return date == null ? null : date.toString();
    }

    static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING_APPROVAL" -> "待审批";
            case "APPROVED" -> "审批通过";
            case "LOCKED" -> "已锁定";
            default -> status;
        };
    }

    static String itemTypeLabel(String itemType) {
        return switch (itemType == null ? "" : itemType) {
            case "EARNING" -> "收入项";
            case "DEDUCTION" -> "扣减项";
            default -> itemType;
        };
    }

    static String itemCategoryLabel(String category) {
        return switch (category == null ? "" : category) {
            case "BASIC" -> "基本工资";
            case "ALLOWANCE" -> "津贴";
            case "BONUS" -> "奖金";
            case "OVERTIME" -> "加班费";
            case "ATTENDANCE" -> "考勤扣减";
            case "OTHER" -> "其他";
            default -> category;
        };
    }

    static String deductionTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "CHILDREN_EDUCATION" -> "子女教育";
            case "CONTINUING_EDUCATION" -> "继续教育";
            case "HOUSING_LOAN" -> "住房贷款利息";
            case "HOUSING_RENT" -> "住房租金";
            case "ELDERLY_CARE" -> "赡养老人";
            case "INFANT_CARE" -> "婴幼儿照护";
            default -> type;
        };
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }
}
