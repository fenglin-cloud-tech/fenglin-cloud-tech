package com.fenglin.cloud.pm.service;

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
 * 项目域通用工具：租户上下文、ID 与单号生成、金额/工时/费率/比例精度、日期解析与状态标签。
 */
public final class PmSupport {

    static final String CURRENCY = "CNY";
    static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");
    static final BigDecimal ZERO_HOURS = new BigDecimal("0.00");

    static final Set<String> PROJECT_TYPES = Set.of("CUSTOMER", "INTERNAL", "RESEARCH");
    static final Set<String> PROJECT_STATUSES = Set.of("DRAFT", "PENDING", "APPROVED", "REJECTED");
    static final Set<String> PRIORITIES = Set.of("HIGH", "MEDIUM", "LOW");
    static final Set<String> REVENUE_METHODS = Set.of("MILESTONE", "PERCENTAGE");
    static final Set<String> CHARTER_STATUSES = Set.of("DRAFT", "CONFIRMED");
    static final Set<String> TASK_STATUSES = Set.of("TODO", "IN_PROGRESS", "BLOCKED", "DONE");
    static final Set<String> MILESTONE_STATUSES = Set.of("PLANNED", "REACHED", "DELAYED");
    static final Set<String> DEPENDENCY_ITEM_TYPES = Set.of("TASK", "MILESTONE");
    static final Set<String> DEPENDENCY_TYPES = Set.of("FS", "SS", "FF", "SF");
    static final Set<String> BASELINE_STATUSES = Set.of("DRAFT", "APPROVED");
    static final Set<String> BUDGET_CATEGORIES = Set.of("LABOR", "EXPENSE", "PURCHASE", "OTHER");
    static final Set<String> TIMESHEET_STATUSES =
            Set.of("DRAFT", "SUBMITTED", "APPROVED", "REJECTED");
    static final Set<String> COST_TYPES = Set.of("LABOR", "EXPENSE", "PURCHASE", "OTHER");
    static final Set<String> MANUAL_COST_TYPES = Set.of("EXPENSE", "PURCHASE", "OTHER");
    static final Set<String> ISSUE_ITEM_TYPES = Set.of("ISSUE", "RISK");
    static final Set<String> ISSUE_STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED");
    static final Set<String> SEVERITIES = Set.of("HIGH", "MEDIUM", "LOW");
    static final Set<String> CHANGE_STATUSES = Set.of("DRAFT", "SUBMITTED", "APPROVED", "REJECTED");
    static final Set<String> INVOICE_STATUSES = Set.of("PLANNED", "INVOICED", "CANCELLED");

    private PmSupport() {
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
        return name == null || name.isBlank() ? operatorId() : name;
    }

    public static String id(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    static BigDecimal amount(BigDecimal value) {
        return (value == null ? ZERO_AMOUNT : value).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal requirePositiveAmount(BigDecimal value, String field) {
        BigDecimal resolved = amount(value);
        if (resolved.signum() <= 0) {
            throw ApiException.badRequest(field + "必须大于 0");
        }
        return resolved;
    }

    static BigDecimal nonNegativeAmount(BigDecimal value, String field) {
        BigDecimal resolved = amount(value);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return resolved;
    }

    static BigDecimal hours(BigDecimal value) {
        return (value == null ? ZERO_HOURS : value).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal entryHours(BigDecimal value) {
        BigDecimal resolved = hours(value);
        if (resolved.compareTo(new BigDecimal("0.50")) < 0
                || resolved.compareTo(new BigDecimal("24.00")) > 0) {
            throw ApiException.badRequest("单条工时必须在 0.5-24 小时之间");
        }
        return resolved;
    }

    static BigDecimal rate(BigDecimal value) {
        BigDecimal resolved = (value == null ? ZERO_AMOUNT : value).setScale(2,
                RoundingMode.HALF_UP);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest("工时费率不能为负数");
        }
        return resolved;
    }

    /** 比例口径为小数（0.10 = 10%），取值 0-1，四位小数。 */
    static BigDecimal ratio(BigDecimal value, String field) {
        BigDecimal resolved = value == null ? BigDecimal.ZERO : value;
        if (resolved.signum() < 0 || resolved.compareTo(BigDecimal.ONE) > 0) {
            throw ApiException.badRequest(field + "取值范围为 0-1（0.20 表示 20%）");
        }
        return resolved.setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal money(BigDecimal hoursValue, BigDecimal hourlyRate) {
        BigDecimal h = hours(hoursValue);
        BigDecimal r = rate(hourlyRate);
        return amount(h.multiply(r));
    }

    static BigDecimal margin(BigDecimal grossProfit, BigDecimal revenue) {
        if (revenue == null || revenue.signum() == 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return grossProfit.divide(revenue, 4, RoundingMode.HALF_UP);
    }

    static int progress(Integer value, int fallback) {
        int resolved = value == null ? fallback : value;
        if (resolved < 0 || resolved > 100) {
            throw ApiException.badRequest("任务进度取值范围为 0-100");
        }
        return resolved;
    }

    /** 工程量：四位小数，必须大于 0。 */
    static BigDecimal quantity(BigDecimal value, String field) {
        BigDecimal resolved = (value == null ? BigDecimal.ZERO : value)
                .setScale(4, RoundingMode.HALF_UP);
        if (resolved.signum() <= 0) {
            throw ApiException.badRequest(field + "必须大于 0");
        }
        return resolved;
    }

    /** 工程量：四位小数，允许为 0（如变更签证未涉及工程量）。 */
    static BigDecimal nonNegativeQuantity(BigDecimal value, String field) {
        BigDecimal resolved = (value == null ? BigDecimal.ZERO : value)
                .setScale(4, RoundingMode.HALF_UP);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return resolved;
    }

    /** 计量期：yyyy-MM。 */
    static String period(String value, String field) {
        String trimmed = requireText(value, field);
        try {
            return YearMonth.parse(trimmed).toString();
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM 格式：" + value);
        }
    }

    static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 校验并返回相关数据。
     *
     * @param value value 入参
     * @param field field 入参
     * @return 处理结果
     */
    public static String requireText(String value, String field) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return trimmed;
    }

    static String defaultIfBlank(String value, String fallback) {
        String trimmed = trimToNull(value);
        return trimmed == null ? fallback : trimmed;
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
        LocalDate resolved = date(value, field, null);
        if (resolved == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return resolved;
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

    static String dateText(LocalDate date) {
        return date == null ? null : date.toString();
    }

    static String projectStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待审批";
            case "APPROVED" -> "已立项";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String projectTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "CUSTOMER" -> "客户交付";
            case "INTERNAL" -> "内部项目";
            case "RESEARCH" -> "研发项目";
            default -> type;
        };
    }

    static String priorityLabel(String priority) {
        return switch (priority == null ? "" : priority) {
            case "HIGH" -> "高";
            case "MEDIUM" -> "中";
            case "LOW" -> "低";
            default -> priority;
        };
    }

    static String revenueMethodLabel(String method) {
        return switch (method == null ? "" : method) {
            case "MILESTONE" -> "按里程碑";
            case "PERCENTAGE" -> "按完工百分比";
            default -> method;
        };
    }

    static String taskStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "TODO" -> "待开始";
            case "IN_PROGRESS" -> "进行中";
            case "BLOCKED" -> "受阻";
            case "DONE" -> "已完成";
            default -> status;
        };
    }

    static String milestoneStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PLANNED" -> "计划中";
            case "REACHED" -> "已达成";
            case "DELAYED" -> "已延期";
            default -> status;
        };
    }

    static String baselineStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "APPROVED" -> "已批准";
            default -> status;
        };
    }

    static String timesheetStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "待审批";
            case "APPROVED" -> "已审批";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String costTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "LABOR" -> "人工成本";
            case "EXPENSE" -> "费用成本";
            case "PURCHASE" -> "采购成本";
            case "OTHER" -> "其他成本";
            default -> type;
        };
    }

    static String issueStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待处理";
            case "IN_PROGRESS" -> "处理中";
            case "RESOLVED" -> "已解决";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String changeStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "待审批";
            case "APPROVED" -> "已批准";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String invoiceStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PLANNED" -> "待开票";
            case "INVOICED" -> "已开票";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String progressReportStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "待审批";
            case "APPROVED" -> "已审批";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String visualProgressStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "CONFIRMED" -> "已确认";
            default -> status;
        };
    }

    static String changeOrderTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "CHANGE" -> "设计变更";
            case "VISA" -> "现场签证";
            default -> type;
        };
    }

    static String changeOrderStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "待审批";
            case "APPROVED" -> "已批准";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String measurementStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "待审批";
            case "APPROVED" -> "已批准";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String subcontractStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "履约中";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String confirmationStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "CONFIRMED" -> "已确认";
            default -> status;
        };
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }
}
