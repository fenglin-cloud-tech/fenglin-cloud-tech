package com.fenglin.cloud.grc.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 合同域通用校验与工具方法：租户上下文、金额精度、日期与时间解析、状态与枚举字典。
 */
public final class GrcSupport {

    static final BigDecimal ZERO = new BigDecimal("0.00");
    static final String DEFAULT_CURRENCY = "CNY";

    static final String STATUS_DRAFT = "DRAFT";
    static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    static final String STATUS_APPROVED = "APPROVED";
    static final String STATUS_SIGNED = "SIGNED";
    static final String STATUS_PERFORMING = "PERFORMING";
    static final String STATUS_RENEWED = "RENEWED";
    static final String STATUS_TERMINATED = "TERMINATED";
    static final String STATUS_ARCHIVED = "ARCHIVED";

    static final Set<String> CONTRACT_STATUSES = Set.of(STATUS_DRAFT, STATUS_PENDING_APPROVAL,
            STATUS_APPROVED, STATUS_SIGNED, STATUS_PERFORMING, STATUS_RENEWED,
            STATUS_TERMINATED, STATUS_ARCHIVED);

    /** 已签署且尚未终结、可继续履约/变更/续签的状态。 */
    static final Set<String> ACTIVE_STATUSES = Set.of(STATUS_SIGNED, STATUS_PERFORMING);

    static final Set<String> TYPE_CATEGORIES = Set.of("SALES", "PURCHASE", "SERVICE", "LEASE",
            "OTHER");
    static final Set<String> COUNTERPARTY_TYPES = Set.of("CUSTOMER", "SUPPLIER", "OTHER");
    static final Set<String> TEMPLATE_STATUSES = Set.of("DRAFT", "ACTIVE", "DISABLED");
    static final Set<String> RISK_LEVELS = Set.of("LOW", "MEDIUM", "HIGH");
    static final Set<String> CLAUSE_CATEGORIES = Set.of("PAYMENT", "DELIVERY", "LIABILITY",
            "CONFIDENTIALITY", "INTELLECTUAL_PROPERTY", "TERMINATION", "OTHER");
    static final Set<String> CHANGE_TYPES = Set.of("CHANGE", "SUPPLEMENT");
    static final Set<String> SIGN_TYPES = Set.of("INTERNAL", "SCAN");
    static final Set<String> MILESTONE_STATUSES = Set.of("PENDING", "DONE", "OVERDUE");
    static final Set<String> REMINDER_TYPES = Set.of("EXPIRY", "RENEWAL", "MILESTONE");
    static final Set<String> REMINDER_STATUSES = Set.of("PENDING", "READ", "DISMISSED");

    private GrcSupport() {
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

    static LocalDate requireDate(String value, String field) {
        LocalDate parsed = date(value, field, null);
        if (parsed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return parsed;
    }

    static Instant instant(String value, Instant fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("签署时间必须为 ISO-8601 时间：" + value);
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

    static String currency(String value) {
        String currency = trimToNull(value);
        if (currency == null) {
            return DEFAULT_CURRENCY;
        }
        String resolved = currency.toUpperCase();
        if (!resolved.matches("[A-Z]{3}")) {
            throw ApiException.badRequest("币种必须为三位 ISO 货币代码：" + value);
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

    /**
     * 处理相关数据。
     *
     * @param value value 入参
     * @return 处理结果
     */
    public static int withinDays(String value) {
        int days = parseInt(value, 30, "withinDays");
        if (days < 1 || days > 365) {
            throw ApiException.badRequest("withinDays 取值范围为 1-365");
        }
        return days;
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

    static String localDateText(LocalDate date) {
        return date == null ? null : date.toString();
    }

    static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "起草中";
            case "PENDING_APPROVAL" -> "审批中";
            case "APPROVED" -> "审批通过";
            case "SIGNED" -> "已签署";
            case "PERFORMING" -> "履约中";
            case "RENEWED" -> "已续签";
            case "TERMINATED" -> "已终止";
            case "ARCHIVED" -> "已归档";
            default -> status;
        };
    }

    static String typeCategoryLabel(String category) {
        return switch (category == null ? "" : category) {
            case "SALES" -> "销售类";
            case "PURCHASE" -> "采购类";
            case "SERVICE" -> "服务类";
            case "LEASE" -> "租赁类";
            case "OTHER" -> "其他";
            default -> category;
        };
    }

    static String counterpartyTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "CUSTOMER" -> "客户";
            case "SUPPLIER" -> "供应商";
            case "OTHER" -> "其他";
            default -> type;
        };
    }

    static String changeTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "CHANGE" -> "变更";
            case "SUPPLEMENT" -> "补充协议";
            default -> type;
        };
    }

    static String signTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "INTERNAL" -> "内部电子签署";
            case "SCAN" -> "线下扫描件";
            default -> type;
        };
    }

    static String milestoneStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待完成";
            case "DONE" -> "已完成";
            case "OVERDUE" -> "已逾期";
            default -> status;
        };
    }

    static String reminderTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "EXPIRY" -> "到期提醒";
            case "RENEWAL" -> "续签提醒";
            case "MILESTONE" -> "里程碑提醒";
            default -> type;
        };
    }

    static String reminderStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待处理";
            case "READ" -> "已读";
            case "DISMISSED" -> "已忽略";
            default -> status;
        };
    }

    static String riskLevelLabel(String level) {
        return switch (level == null ? "" : level) {
            case "LOW" -> "低风险";
            case "MEDIUM" -> "中风险";
            case "HIGH" -> "高风险";
            default -> level;
        };
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }
}
