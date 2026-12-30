package com.fenglin.cloud.mom;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 制造域通用工具：租户上下文、ID 与单号生成、数量/工时精度、日期解析、状态与枚举标签。
 */
final class MomSupport {

    static final BigDecimal ZERO_QTY = new BigDecimal("0.0000");
    static final BigDecimal ZERO_MINUTE = new BigDecimal("0.00");

    static final Set<String> MATERIAL_CATEGORIES =
            Set.of("RAW", "SEMI_FINISHED", "FINISHED", "PACKAGING");
    static final Set<String> MATERIAL_TYPES = Set.of("MAKE", "BUY");
    static final Set<String> SOURCE_TYPES = Set.of("LOCAL", "SCM");
    static final Set<String> PLANNING_STRATEGIES = Set.of("MTS", "MTO");
    static final Set<String> ACTIVE_STATUSES = Set.of("ACTIVE", "DISABLED");
    static final Set<String> BOM_STATUSES = Set.of("DRAFT", "RELEASED", "OBSOLETE");
    static final Set<String> ROUTING_STATUSES = Set.of("DRAFT", "RELEASED", "OBSOLETE");
    static final Set<String> ECN_TYPES = Set.of("BOM", "ROUTING", "BOTH");
    static final Set<String> ECN_STATUSES =
            Set.of("DRAFT", "PENDING", "APPROVED", "REJECTED", "EFFECTIVE");
    static final Set<String> ECN_ACTIONS = Set.of("ADD", "UPDATE", "REMOVE");
    static final Set<String> MPS_STATUSES = Set.of("DRAFT", "RELEASED", "CLOSED");
    static final Set<String> MRP_STATUSES = Set.of("COMPLETED", "FAILED");
    static final Set<String> PLANNED_ORDER_STATUSES = Set.of("PLANNED", "CONVERTED", "CANCELLED");
    static final Set<String> ORDER_TYPES = Set.of("MAKE", "BUY");
    static final Set<String> ORDER_STATUSES =
            Set.of("DRAFT", "RELEASED", "IN_PROGRESS", "COMPLETED", "CLOSED", "CANCELLED");
    static final Set<String> PRIORITY_RULES = Set.of("DUE_DATE", "PRIORITY", "FIFO");
    static final Set<String> CALENDAR_STATUSES = Set.of("WORKING", "HOLIDAY");

    // MOM-02 车间执行
    static final Set<String> TEAM_STATUSES = Set.of("ACTIVE", "DISABLED");
    static final Set<String> DISPATCH_STATUSES =
            Set.of("DISPATCHED", "IN_PROGRESS", "COMPLETED", "CANCELLED");
    static final Set<String> BARCODE_TYPES = Set.of("ORDER", "BATCH", "OPERATION");
    static final Set<String> BARCODE_STATUSES = Set.of("ACTIVE", "VOID");
    static final Set<String> ANDON_TYPES =
            Set.of("EQUIPMENT", "MATERIAL", "QUALITY", "PROCESS", "SAFETY");
    static final Set<String> ANDON_LEVELS = Set.of("L1", "L2", "L3");

    // MOM-03 质量管理
    static final Set<String> INSPECTION_TYPES = Set.of("IQC", "IPQC", "OQC");
    static final Set<String> INSPECTION_RESULTS =
            Set.of("PENDING", "PASS", "FAIL", "CONDITIONAL");
    static final Set<String> INSPECTION_STATUSES = Set.of("DRAFT", "COMPLETED");
    static final Set<String> INSPECTION_ITEM_TYPES = Set.of("MEASURE", "ATTRIBUTE", "VISUAL");
    static final Set<String> NCR_DEFECT_TYPES =
            Set.of("MATERIAL", "PROCESS", "FUNCTION", "APPEARANCE");
    static final Set<String> NCR_SEVERITIES = Set.of("MINOR", "MAJOR", "CRITICAL");
    static final Set<String> NCR_DISPOSITIONS =
            Set.of("REWORK", "REPAIR", "SCRAP", "RETURN", "ACCEPT");
    static final Set<String> NCR_STATUSES = Set.of("OPEN", "DISPOSED", "CLOSED");
    static final Set<String> EIGHTD_STATUSES = Set.of("DRAFT", "IN_PROGRESS", "CLOSED");
    static final Set<String> TRACE_TYPES = Set.of("BATCH", "SERIAL");
    static final Set<String> TRACE_EVENTS = Set.of("PRODUCE", "CONSUME", "INSPECT", "DISPATCH");
    static final Set<String> SPC_CHART_TYPES = Set.of("XBAR_R", "XR", "P", "NP");

    // MOM-04 设备与 TPM
    static final Set<String> EQUIPMENT_TYPES =
            Set.of("MACHINE", "ROBOT", "INSTRUMENT", "UTILITY");
    static final Set<String> EQUIPMENT_STATUSES =
            Set.of("RUNNING", "IDLE", "MAINTENANCE", "FAULT", "SCRAPPED");
    static final Set<String> CHECK_PLAN_TYPES = Set.of("CHECK", "MAINTENANCE");
    static final Set<String> CHECK_PLAN_STATUSES = Set.of("ACTIVE", "PAUSED");
    static final Set<String> CHECK_TASK_STATUSES = Set.of("PENDING", "DONE", "OVERDUE");
    static final Set<String> CHECK_RESULTS = Set.of("OK", "NG");
    static final Set<String> MAINTENANCE_TYPES = Set.of("REPAIR", "PREVENTIVE", "IMPROVE");
    static final Set<String> MAINTENANCE_PRIORITIES = Set.of("HIGH", "MEDIUM", "LOW");
    static final Set<String> MAINTENANCE_STATUSES =
            Set.of("OPEN", "IN_PROGRESS", "COMPLETED", "CLOSED", "CANCELLED");
    static final Set<String> SPARE_ISSUE_STATUSES = Set.of("ISSUED", "RETURNED");
    static final Set<String> DOWNTIME_TYPES = Set.of("UNPLANNED", "PLANNED", "SETUP", "IDLE");
    static final Set<String> QUALITY_FLAGS = Set.of("GOOD", "BAD");

    // MOM-V01 制造成本核算
    static final Set<String> COST_ELEMENTS = Set.of("MATERIAL", "LABOR", "OVERHEAD");
    static final Set<String> COST_SOURCES =
            Set.of("SCM_ISSUE", "PAYROLL", "OVERHEAD", "ALLOCATION", "MANUAL");
    static final Set<String> COST_STANDARD_STATUSES = Set.of("DRAFT", "RELEASED", "OBSOLETE");
    static final Set<String> COST_RUN_STATUSES = Set.of("COMPLETED", "FAILED");

    private MomSupport() {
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

    static String id(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    static BigDecimal qty(BigDecimal value) {
        return (value == null ? ZERO_QTY : value).setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal minutes(BigDecimal value) {
        return (value == null ? ZERO_MINUTE : value).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal percent(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    /** 金额：DECIMAL(20,4)。 */
    static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    /** 费率/单价：DECIMAL(20,6)。 */
    static BigDecimal rate(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(6, RoundingMode.HALF_UP);
    }

    static BigDecimal nonNegativeMoney(BigDecimal value, String field) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        if (value.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return money(value);
    }

    /**
     * 会计期间：yyyy-MM。缺省取当前月，非法格式返回 400。
     */
    static String period(String value, String field, String fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            if (fallback == null) {
                throw ApiException.badRequest(field + "不能为空");
            }
            return fallback;
        }
        try {
            return java.time.YearMonth.parse(trimmed).toString();
        } catch (java.time.format.DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM 格式：" + value);
        }
    }

    static String currentPeriod() {
        return java.time.YearMonth.now().toString();
    }

    static String previousPeriod(String period) {
        return java.time.YearMonth.parse(period).minusMonths(1).toString();
    }

    static String costElementLabel(String element) {
        return switch (element == null ? "" : element) {
            case "MATERIAL" -> "直接材料";
            case "LABOR" -> "直接人工";
            case "OVERHEAD" -> "制造费用";
            default -> element;
        };
    }

    static String varianceTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "PRICE" -> "价差";
            case "QUANTITY" -> "量差";
            case "RATE" -> "工资率差异";
            case "EFFICIENCY" -> "效率差异";
            case "SPENDING" -> "耗费差异";
            case "VOLUME" -> "产量差异";
            case "TOTAL" -> "总差异";
            default -> type;
        };
    }

    static String costStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "SETTLED" -> "已结转";
            case "WIP" -> "在制";
            case "COMPLETED" -> "已完成";
            case "FAILED" -> "失败";
            case "OPEN" -> "进行中";
            case "CLOSED" -> "已关闭";
            case "RELEASED" -> "已发布";
            case "OBSOLETE" -> "已失效";
            default -> statusLabel(status);
        };
    }

    static BigDecimal positive(BigDecimal value, String field) {
        if (value == null || value.signum() <= 0) {
            throw ApiException.badRequest(field + "必须大于 0");
        }
        return qty(value);
    }

    static BigDecimal nonNegative(BigDecimal value, String field) {
        if (value == null) {
            return ZERO_QTY;
        }
        if (value.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return qty(value);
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

    /**
     * 时间解析：优先 ISO-8601 带时区（2026-12-18T08:00:00Z），也接受本地日期时间（空格或 T 分隔）。
     */
    static Timestamp timestamp(String value, String field, Timestamp fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return Timestamp.from(Instant.parse(trimmed));
        } catch (DateTimeParseException ignored) {
            // 继续按本地日期时间解析
        }
        try {
            return Timestamp.valueOf(trimmed.replace('T', ' '));
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest(field + " 必须为 ISO-8601 时间：" + value);
        }
    }

    static String enumValue(String value, Set<String> allowed, String field, String fallback) {        String trimmed = trimToNull(value);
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
        if (size < 1 || size > 200) {
            throw ApiException.badRequest("size 取值范围为 1-200");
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

    static Timestamp now() {
        return Timestamp.from(Instant.now());
    }

    static String materialCategoryLabel(String category) {
        return switch (category == null ? "" : category) {
            case "RAW" -> "原材料";
            case "SEMI_FINISHED" -> "半成品";
            case "FINISHED" -> "成品";
            case "PACKAGING" -> "包装物";
            default -> category;
        };
    }

    static String materialTypeLabel(String type) {
        return "BUY".equals(type) ? "外购" : "自制";
    }

    static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "RELEASED" -> "已发布";
            case "OBSOLETE" -> "已失效";
            case "PENDING" -> "待审批";
            case "APPROVED" -> "已审批";
            case "REJECTED" -> "已驳回";
            case "EFFECTIVE" -> "已生效";
            case "PLANNED" -> "已计划";
            case "CONVERTED" -> "已转工单";
            case "CANCELLED" -> "已取消";
            case "CLOSED" -> "已关闭";
            case "COMPLETED" -> "已完成";
            case "IN_PROGRESS" -> "执行中";
            case "ACTIVE" -> "启用";
            case "DISABLED" -> "停用";
            default -> status;
        };
    }

    static String orderStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "RELEASED" -> "已下达";
            case "IN_PROGRESS" -> "执行中";
            case "COMPLETED" -> "已完工";
            case "CLOSED" -> "已关闭";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String dispatchStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DISPATCHED" -> "已派工";
            case "IN_PROGRESS" -> "执行中";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String inspectionTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "IQC" -> "来料检验";
            case "IPQC" -> "过程检验";
            case "OQC" -> "出货检验";
            default -> type;
        };
    }

    static String inspectionResultLabel(String result) {
        return switch (result == null ? "" : result) {
            case "PASS" -> "合格";
            case "FAIL" -> "不合格";
            case "CONDITIONAL" -> "让步接收";
            case "PENDING" -> "待判定";
            case "OK" -> "正常";
            case "NG" -> "异常";
            default -> result;
        };
    }

    static String ncrStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待处置";
            case "DISPOSED" -> "已处置";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String equipmentStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "RUNNING" -> "运行中";
            case "IDLE" -> "待机";
            case "MAINTENANCE" -> "保养中";
            case "FAULT" -> "故障";
            case "SCRAPPED" -> "已报废";
            default -> status;
        };
    }

    static String checkTaskStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待执行";
            case "DONE" -> "已完成";
            case "OVERDUE" -> "已逾期";
            default -> status;
        };
    }

    static String maintenanceStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待维修";
            case "IN_PROGRESS" -> "维修中";
            case "COMPLETED" -> "已完工";
            case "CLOSED" -> "已关闭";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String barcodeTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "ORDER" -> "工单条码";
            case "BATCH" -> "批次条码";
            case "OPERATION" -> "工序条码";
            default -> type;
        };
    }

    static String andonTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "EQUIPMENT" -> "设备异常";
            case "MATERIAL" -> "物料异常";
            case "QUALITY" -> "质量异常";
            case "PROCESS" -> "工艺异常";
            case "SAFETY" -> "安全异常";
            default -> type;
        };
    }

    static String traceEventLabel(String event) {
        return switch (event == null ? "" : event) {
            case "PRODUCE" -> "生产";
            case "CONSUME" -> "消耗";
            case "INSPECT" -> "检验";
            case "DISPATCH" -> "派工";
            default -> event;
        };
    }

    static String planTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "CHECK" -> "点检";
            case "MAINTENANCE" -> "保养";
            default -> type;
        };
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }

    static <T> List<T> emptyIfNull(List<T> items) {
        return items == null ? List.of() : items;
    }
}
