package com.fenglin.cloud.crm.service;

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
 * 客户域通用工具：租户上下文、ID 与单号生成、金额/折扣/概率精度、日期解析、状态标签。
 */
public final class CrmSupport {

    static final String CURRENCY = "CNY";
    static final BigDecimal ZERO_AMOUNT = new BigDecimal("0.00");
    static final BigDecimal ZERO_QTY = new BigDecimal("0.0000");

    /** 折扣率超过 10% 的报价必须由具备 crm:quote:approve 的审批人批准。 */
    static final BigDecimal DISCOUNT_APPROVAL_THRESHOLD = new BigDecimal("0.10");

    static final Set<String> ACCOUNT_LEVELS = Set.of("KA", "A", "B", "C");
    static final Set<String> ACCOUNT_SCALES = Set.of("LARGE", "MEDIUM", "SMALL", "MICRO");
    static final Set<String> ACCOUNT_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> CONTACT_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> ACTIVITY_TYPES = Set.of("CALL", "VISIT", "EMAIL", "MEETING", "NOTE");
    static final Set<String> LEAD_SOURCES = Set.of("WEBSITE", "PHONE", "EXHIBITION", "REFERRAL",
            "PARTNER", "ADVERTISEMENT", "OTHER");
    static final Set<String> LEAD_STATUSES = Set.of("NEW", "QUALIFIED", "CONVERTED", "INVALID");
    static final Set<String> OPPORTUNITY_STAGES =
            Set.of("QUALIFICATION", "SOLUTION", "NEGOTIATION", "WON", "LOST");
    static final Set<String> QUOTE_STATUSES = Set.of("DRAFT", "PENDING", "APPROVED", "REJECTED");
    static final Set<String> CONTRACT_STATUSES =
            Set.of("DRAFT", "PENDING", "SIGNED", "PERFORMING", "COMPLETED", "TERMINATED");

    static final Set<String> ORDER_SOURCES = Set.of("QUOTE", "CONTRACT", "MANUAL");
    static final Set<String> ORDER_STATUSES = Set.of("DRAFT", "CONFIRMED", "ALLOCATED",
            "SHIPPED", "RECEIVED", "CLOSED", "CANCELLED");
    static final Set<String> ORDER_OPEN_STATUSES =
            Set.of("DRAFT", "CONFIRMED", "ALLOCATED", "SHIPPED", "RECEIVED");
    static final Set<String> PAYMENT_STATUSES =
            Set.of("UNPAID", "PARTIALLY_PAID", "PAID");
    static final Set<String> INVOICE_STATUSES =
            Set.of("NOT_INVOICED", "PARTIALLY_INVOICED", "INVOICED");
    static final Set<String> PAYMENT_METHODS =
            Set.of("BANK_TRANSFER", "CASH", "CHECK", "ONLINE", "OTHER");
    static final Set<String> MEMBER_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> POINTS_CHANGE_TYPES = Set.of("EARN", "REDEEM", "ADJUST", "EXPIRE");
    static final Set<String> COUPON_TYPES = Set.of("AMOUNT", "DISCOUNT");
    static final Set<String> COUPON_STATUSES = Set.of("UNUSED", "USED", "EXPIRED");
    static final Set<String> CAMPAIGN_STATUSES =
            Set.of("DRAFT", "LAUNCHED", "COMPLETED", "CANCELLED");
    static final Set<String> CAMPAIGN_TYPES =
            Set.of("PROMOTION", "NEW_PRODUCT", "LEAD_GEN", "RETENTION");
    static final Set<String> CAMPAIGN_MEMBER_STATUSES =
            Set.of("INVITED", "JOINED", "CONVERTED");

    // ---------------------------------------------------------------- 售后服务与工单

    static final Set<String> ENGINEER_LEVELS = Set.of("JUNIOR", "MID", "SENIOR");
    static final Set<String> ENGINEER_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> SERVICE_LEVELS = Set.of("PLATINUM", "GOLD", "SILVER", "BRONZE");
    static final Set<String> SERVICE_CONTRACT_STATUSES =
            Set.of("DRAFT", "ACTIVE", "EXPIRED", "TERMINATED");
    static final Set<String> MAINTENANCE_CYCLE_TYPES =
            Set.of("WEEKLY", "MONTHLY", "QUARTERLY", "HALF_YEAR", "YEARLY");
    static final Set<String> PLAN_STATUSES = Set.of("ACTIVE", "PAUSED", "COMPLETED");
    static final Set<String> SERVICE_TYPES =
            Set.of("REPAIR", "INSTALL", "MAINTENANCE", "CONSULT", "OTHER");
    static final Set<String> SERVICE_PRIORITIES = Set.of("URGENT", "HIGH", "NORMAL", "LOW");
    static final Set<String> FOLLOW_UP_METHODS = Set.of("PHONE", "VISIT", "EMAIL");
    static final Set<String> PART_USAGE_STATUSES = Set.of("REQUESTED", "ISSUED", "RETURNED");

    // ---------------------------------------------------------------- 渠道与经销

    static final Set<String> DEALER_LEVELS = Set.of("S", "A", "B", "C");
    static final Set<String> DEALER_STATUSES =
            Set.of("PENDING", "ACTIVE", "SUSPENDED", "REJECTED");
    static final Set<String> CHANNEL_POLICY_STATUSES = Set.of("DRAFT", "ACTIVE", "EXPIRED");
    static final Set<String> REBATE_BASES = Set.of("ORDER_AMOUNT", "SALES_AMOUNT");
    static final Set<String> PERIOD_TYPES = Set.of("MONTHLY", "QUARTERLY", "YEARLY");
    static final Set<String> REBATE_RULE_STATUSES = Set.of("DRAFT", "ACTIVE", "INACTIVE");
    static final Set<String> SETTLEMENT_STATUSES = Set.of("DRAFT", "SETTLED", "CANCELLED");
    static final Set<String> CHANNEL_ORDER_STATUSES =
            Set.of("DRAFT", "SUBMITTED", "CONFIRMED", "SHIPPED", "CLOSED", "CANCELLED");

    private CrmSupport() {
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

    static BigDecimal money(BigDecimal quantity, BigDecimal unitPrice) {
        BigDecimal q = quantity == null ? ZERO_QTY : quantity;
        BigDecimal p = unitPrice == null ? ZERO_QTY : unitPrice;
        return amount(q.multiply(p));
    }

    static BigDecimal qty(BigDecimal value) {
        return (value == null ? ZERO_QTY : value).setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal unitPrice(BigDecimal value, String field) {
        BigDecimal resolved = (value == null ? ZERO_QTY : value).setScale(4, RoundingMode.HALF_UP);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return resolved;
    }

    /** 只读展示用单价精度，不参与校验。 */
    static BigDecimal unitPriceValue(BigDecimal value) {
        return (value == null ? ZERO_QTY : value).setScale(4, RoundingMode.HALF_UP);
    }

    /** 折扣率口径为小数（0.10 = 10%），取值 0-1，四位小数。 */
    static BigDecimal rate(BigDecimal value, String field) {
        BigDecimal resolved = value == null ? BigDecimal.ZERO : value;
        if (resolved.signum() < 0 || resolved.compareTo(BigDecimal.ONE) > 0) {
            throw ApiException.badRequest(field + "取值范围为 0-1（0.10 表示 10%）");
        }
        return resolved.setScale(4, RoundingMode.HALF_UP);
    }

    static int probability(Integer value, int fallback, String field) {
        int resolved = value == null ? fallback : value;
        if (resolved < 0 || resolved > 100) {
            throw ApiException.badRequest(field + "取值范围为 0-100");
        }
        return resolved;
    }

    static BigDecimal forecast(BigDecimal amountValue, int probability) {
        BigDecimal base = amount(amountValue);
        return base.multiply(BigDecimal.valueOf(probability))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    static int defaultProbability(String stage) {
        return switch (stage == null ? "" : stage) {
            case "SOLUTION" -> 40;
            case "NEGOTIATION" -> 60;
            case "WON" -> 100;
            case "LOST" -> 0;
            default -> 20;
        };
    }

    /**
     * 裁剪相关数据。
     *
     * @param value value 入参
     * @return 处理结果
     */
    public static String trimToNull(String value) {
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

    /** 可空枚举：缺省返回 null，其余口径与 {@link #enumValue} 一致。 */
    static String optionalEnumValue(String value, Set<String> allowed, String field) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        return enumValue(trimmed, allowed, field, null);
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

    static String accountLevelLabel(String level) {
        return switch (level == null ? "" : level) {
            case "KA" -> "战略客户";
            case "A" -> "重点客户";
            case "B" -> "普通客户";
            case "C" -> "潜在客户";
            default -> level;
        };
    }

    static String accountScaleLabel(String scale) {
        return switch (scale == null ? "" : scale) {
            case "LARGE" -> "大型企业";
            case "MEDIUM" -> "中型企业";
            case "SMALL" -> "小型企业";
            case "MICRO" -> "微型企业";
            default -> scale;
        };
    }

    static String accountStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "合作中";
            case "INACTIVE" -> "已停用";
            default -> status;
        };
    }

    static String activityTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "CALL" -> "电话";
            case "VISIT" -> "拜访";
            case "EMAIL" -> "邮件";
            case "MEETING" -> "会议";
            case "NOTE" -> "备注";
            default -> type;
        };
    }

    static String leadSourceLabel(String source) {
        return switch (source == null ? "" : source) {
            case "WEBSITE" -> "官网";
            case "PHONE" -> "电话";
            case "EXHIBITION" -> "展会";
            case "REFERRAL" -> "转介绍";
            case "PARTNER" -> "渠道伙伴";
            case "ADVERTISEMENT" -> "广告投放";
            case "OTHER" -> "其他";
            default -> source;
        };
    }

    static String leadStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "NEW" -> "新线索";
            case "QUALIFIED" -> "已确认";
            case "CONVERTED" -> "已转化";
            case "INVALID" -> "无效线索";
            default -> status;
        };
    }

    static String opportunityStageLabel(String stage) {
        return switch (stage == null ? "" : stage) {
            case "QUALIFICATION" -> "资格确认";
            case "SOLUTION" -> "方案设计";
            case "NEGOTIATION" -> "商务谈判";
            case "WON" -> "已赢单";
            case "LOST" -> "已输单";
            default -> stage;
        };
    }

    static String quoteStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待审批";
            case "APPROVED" -> "已审批";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String contractStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待签署";
            case "SIGNED" -> "已签署";
            case "PERFORMING" -> "履约中";
            case "COMPLETED" -> "已完成";
            case "TERMINATED" -> "已终止";
            default -> status;
        };
    }

    static String orderSourceLabel(String source) {
        return switch (source == null ? "" : source) {
            case "QUOTE" -> "报价转入";
            case "CONTRACT" -> "合同转入";
            case "MANUAL" -> "手工录入";
            default -> source;
        };
    }

    static String orderStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "CONFIRMED" -> "已确认";
            case "ALLOCATED" -> "已分配";
            case "SHIPPED" -> "已发货";
            case "RECEIVED" -> "已签收";
            case "CLOSED" -> "已关闭";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String paymentStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "UNPAID" -> "未回款";
            case "PARTIALLY_PAID" -> "部分回款";
            case "PAID" -> "已回款";
            default -> status;
        };
    }

    static String invoiceStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "NOT_INVOICED" -> "未开票";
            case "PARTIALLY_INVOICED" -> "部分开票";
            case "INVOICED" -> "已开票";
            default -> status;
        };
    }

    static String shipmentStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "SHIPPED" -> "已发货";
            case "RECEIVED" -> "已签收";
            default -> status;
        };
    }

    static String returnStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "APPLIED" -> "已申请";
            case "COMPLETED" -> "已完成";
            default -> status;
        };
    }

    static String memberStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "正常";
            case "INACTIVE" -> "已停用";
            default -> status;
        };
    }

    static String couponTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "AMOUNT" -> "满减券";
            case "DISCOUNT" -> "折扣券";
            default -> type;
        };
    }

    static String couponStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "UNUSED" -> "未使用";
            case "USED" -> "已使用";
            case "EXPIRED" -> "已过期";
            default -> status;
        };
    }

    static String campaignStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "LAUNCHED" -> "已启动";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String campaignTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "PROMOTION" -> "促销活动";
            case "NEW_PRODUCT" -> "新品推广";
            case "LEAD_GEN" -> "线索获取";
            case "RETENTION" -> "会员留存";
            default -> type;
        };
    }

    // ---------------------------------------------------------------- 售后服务与工单标签

    static String engineerLevelLabel(String level) {
        return switch (level == null ? "" : level) {
            case "JUNIOR" -> "初级工程师";
            case "MID" -> "中级工程师";
            case "SENIOR" -> "高级工程师";
            default -> level;
        };
    }

    static String engineerStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "可派单";
            case "INACTIVE" -> "已停用";
            default -> status;
        };
    }

    static String serviceContractStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "ACTIVE" -> "服务中";
            case "EXPIRED" -> "已到期";
            case "TERMINATED" -> "已终止";
            default -> status;
        };
    }

    static String planStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "执行中";
            case "PAUSED" -> "已暂停";
            case "COMPLETED" -> "已完成";
            default -> status;
        };
    }

    static String cycleTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "WEEKLY" -> "每周";
            case "MONTHLY" -> "每月";
            case "QUARTERLY" -> "每季度";
            case "HALF_YEAR" -> "每半年";
            case "YEARLY" -> "每年";
            default -> type;
        };
    }

    static String serviceTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "REPAIR" -> "故障报修";
            case "INSTALL" -> "安装调试";
            case "MAINTENANCE" -> "保养维护";
            case "CONSULT" -> "咨询支持";
            case "OTHER" -> "其他";
            default -> type;
        };
    }

    static String servicePriorityLabel(String priority) {
        return switch (priority == null ? "" : priority) {
            case "URGENT" -> "紧急";
            case "HIGH" -> "高";
            case "NORMAL" -> "普通";
            case "LOW" -> "低";
            default -> priority;
        };
    }

    static String serviceRequestStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "NEW" -> "待派单";
            case "ASSIGNED" -> "已派单";
            case "IN_PROGRESS" -> "处理中";
            case "COMPLETED" -> "已完工";
            case "FOLLOW_UP" -> "待关闭";
            case "CLOSED" -> "已关闭";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String slaStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "NORMAL" -> "正常";
            case "WARNING" -> "即将超时";
            case "BREACHED" -> "已超时";
            case "ESCALATED" -> "已升级";
            default -> status;
        };
    }

    static String partUsageStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "REQUESTED" -> "待发放";
            case "ISSUED" -> "已领用";
            case "RETURNED" -> "已退库";
            default -> status;
        };
    }

    static String followUpMethodLabel(String method) {
        return switch (method == null ? "" : method) {
            case "PHONE" -> "电话回访";
            case "VISIT" -> "上门回访";
            case "EMAIL" -> "邮件回访";
            default -> method;
        };
    }

    // ---------------------------------------------------------------- 渠道与经销标签

    static String dealerLevelLabel(String level) {
        return switch (level == null ? "" : level) {
            case "S" -> "战略经销商";
            case "A" -> "核心经销商";
            case "B" -> "标准经销商";
            case "C" -> "普通经销商";
            default -> level;
        };
    }

    static String dealerStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待审核";
            case "ACTIVE" -> "合作中";
            case "SUSPENDED" -> "已暂停";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }

    static String channelPolicyStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "ACTIVE" -> "已生效";
            case "EXPIRED" -> "已失效";
            default -> status;
        };
    }

    static String rebateBasisLabel(String basis) {
        return switch (basis == null ? "" : basis) {
            case "ORDER_AMOUNT" -> "渠道订单金额";
            case "SALES_AMOUNT" -> "渠道销售金额";
            default -> basis;
        };
    }

    static String periodTypeLabel(String periodType) {
        return switch (periodType == null ? "" : periodType) {
            case "MONTHLY" -> "月结";
            case "QUARTERLY" -> "季结";
            case "YEARLY" -> "年结";
            default -> periodType;
        };
    }

    static String rebateRuleStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "ACTIVE" -> "执行中";
            case "INACTIVE" -> "已停用";
            default -> status;
        };
    }

    static String settlementStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "待结算";
            case "SETTLED" -> "已结算";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String channelOrderStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "已报单";
            case "CONFIRMED" -> "已确认";
            case "SHIPPED" -> "已发货";
            case "CLOSED" -> "已关闭";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }

    static <T> List<T> emptyIfNull(List<T> items) {
        return items == null ? List.of() : items;
    }

    static String joinTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return null;
        }
        String joined = tags.stream().map(CrmSupport::trimToNull).filter(tag -> tag != null)
                .distinct().reduce((left, right) -> left + "," + right).orElse(null);
        return joined;
    }

    static List<String> splitTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return List.of(tags.split(",")).stream().map(String::trim).filter(tag -> !tag.isEmpty())
                .toList();
    }
}
