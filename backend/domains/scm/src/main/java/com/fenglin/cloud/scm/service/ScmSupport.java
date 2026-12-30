package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 供应链通用工具：租户上下文、ID 与单号生成、金额/数量精度、日期解析、状态标签。
 */
final class ScmSupport {

    static final String CURRENCY = "CNY";
    static final BigDecimal ZERO_QTY = new BigDecimal("0.0000");
    static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");

    static final Set<String> SUPPLIER_LEVELS = Set.of("STRATEGIC", "KEY", "GENERAL", "TEMPORARY");
    static final Set<String> SUPPLIER_STATUSES =
            Set.of("DRAFT", "PENDING", "APPROVED", "FROZEN", "BLACKLISTED", "REJECTED");
    static final Set<String> QUALIFICATION_TYPES = Set.of("BUSINESS_LICENSE", "QUALITY_CERT",
            "SOFTWARE_CERT", "TAX_CERT", "BANK_CERT", "OTHER");
    static final Set<String> REQUISITION_STATUSES =
            Set.of("DRAFT", "PENDING", "APPROVED", "REJECTED", "CLOSED");
    static final Set<String> RFQ_STATUSES = Set.of("DRAFT", "QUOTING", "EVALUATED", "CLOSED");
    static final Set<String> ORDER_STATUSES = Set.of("DRAFT", "PENDING", "APPROVED",
            "PARTIALLY_RECEIVED", "RECEIVED", "CLOSED", "CANCELLED", "REJECTED");
    static final Set<String> RECEIPT_TYPES = Set.of("RECEIPT", "RETURN");
    static final Set<String> MOVEMENT_TYPES = Set.of("RECEIPT", "RETURN", "ISSUE", "TRANSFER_IN",
            "TRANSFER_OUT", "STOCKTAKE_GAIN", "STOCKTAKE_LOSS", "ADJUST_GAIN", "ADJUST_LOSS");

    private ScmSupport() {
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

    static BigDecimal price(BigDecimal value) {
        return (value == null ? ZERO_QTY : value).setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal amount(BigDecimal value) {
        return (value == null ? ZERO_AMOUNT : value).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal amount(BigDecimal quantity, BigDecimal unitPrice) {
        BigDecimal q = quantity == null ? ZERO_QTY : quantity;
        BigDecimal p = unitPrice == null ? ZERO_QTY : unitPrice;
        return amount(q.multiply(p));
    }

    static BigDecimal score(BigDecimal value, String field) {
        BigDecimal resolved = value == null ? BigDecimal.ZERO : value;
        if (resolved.compareTo(BigDecimal.ZERO) < 0
                || resolved.compareTo(new BigDecimal("100")) > 0) {
            throw ApiException.badRequest(field + "取值范围为 0-100");
        }
        return resolved.setScale(2, RoundingMode.HALF_UP);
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

    static String dateText(LocalDate date) {
        return date == null ? null : date.toString();
    }

    static String supplierStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待审核";
            case "APPROVED" -> "已准入";
            case "FROZEN" -> "已冻结";
            case "BLACKLISTED" -> "黑名单";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String supplierLevelLabel(String level) {
        return switch (level == null ? "" : level) {
            case "STRATEGIC" -> "战略供应商";
            case "KEY" -> "重点供应商";
            case "GENERAL" -> "一般供应商";
            case "TEMPORARY" -> "临时供应商";
            default -> level;
        };
    }

    static String requisitionStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待审批";
            case "APPROVED" -> "已审批";
            case "REJECTED" -> "已驳回";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String rfqStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "QUOTING" -> "报价中";
            case "EVALUATED" -> "已比价";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    static String orderStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待审批";
            case "APPROVED" -> "已审批";
            case "PARTIALLY_RECEIVED" -> "部分收货";
            case "RECEIVED" -> "已收货";
            case "CLOSED" -> "已关闭";
            case "CANCELLED" -> "已取消";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String receiptTypeLabel(String type) {
        return "RETURN".equals(type) ? "退货" : "收货";
    }

    static String stocktakeStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "COUNTING" -> "盘点中";
            case "COMPLETED" -> "已盘点";
            case "ADJUSTED" -> "已调整";
            default -> status;
        };
    }

    static String movementLabel(String type) {
        return switch (type == null ? "" : type) {
            case "RECEIPT" -> "采购入库";
            case "RETURN" -> "采购退货";
            case "ISSUE" -> "领用出库";
            case "TRANSFER_IN" -> "调拨入库";
            case "TRANSFER_OUT" -> "调拨出库";
            case "STOCKTAKE_GAIN" -> "盘盈调整";
            case "STOCKTAKE_LOSS" -> "盘亏调整";
            case "ADJUST_GAIN" -> "手工调增";
            case "ADJUST_LOSS" -> "手工调减";
            default -> type;
        };
    }

    /**
     * 移动加权平均：新成本 = (原数量 × 原成本 + 入库数量 × 入库单价) ÷ (原数量 + 入库数量)。
     */
    static BigDecimal weightedAverage(BigDecimal oldQty, BigDecimal oldCost, BigDecimal inQty,
                                      BigDecimal inPrice) {
        BigDecimal q1 = oldQty == null ? ZERO_QTY : oldQty;
        BigDecimal q2 = inQty == null ? ZERO_QTY : inQty;
        BigDecimal totalQty = q1.add(q2);
        if (totalQty.signum() <= 0) {
            return price(inPrice);
        }
        BigDecimal oldValue = q1.multiply(oldCost == null ? ZERO_QTY : oldCost);
        BigDecimal inValue = q2.multiply(inPrice == null ? ZERO_QTY : inPrice);
        return oldValue.add(inValue).divide(totalQty, 4, RoundingMode.HALF_UP);
    }

    static String grade(BigDecimal totalScore) {
        if (totalScore == null) {
            return "D";
        }
        if (totalScore.compareTo(new BigDecimal("90")) >= 0) {
            return "A_PLUS";
        }
        if (totalScore.compareTo(new BigDecimal("80")) >= 0) {
            return "A";
        }
        if (totalScore.compareTo(new BigDecimal("70")) >= 0) {
            return "B";
        }
        if (totalScore.compareTo(new BigDecimal("60")) >= 0) {
            return "C";
        }
        return "D";
    }

    static String gradeLabel(String grade) {
        return switch (grade == null ? "" : grade) {
            case "A_PLUS" -> "A+ 优秀";
            case "A" -> "A 良好";
            case "B" -> "B 合格";
            case "C" -> "C 待改进";
            case "D" -> "D 不合格";
            default -> grade;
        };
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }

    static <T> List<T> emptyIfNull(List<T> items) {
        return items == null ? List.of() : items;
    }
}
