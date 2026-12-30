package com.fenglin.cloud.billing.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * 计费接口 DTO：金额与数量使用字符串，时间使用 ISO-8601 UTC，遵循 04 §1 契约规范。
 */
public final class BillingDtos {

    private BillingDtos() {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record PlanSummary(String planCode, String productCode, String planName, String edition,
                              String status, int latestVersion, String description) {
    }

    /**
     * 明细记录，作为计费域内部传递的数据载体。
     */
    public record PlanDetail(String planCode, String productCode, String planName, String edition,
                             String status, int latestVersion, String description,
                             PlanVersionView version, List<MeterView> meters, List<UnitView> units,
                             Map<String, String> entitlements) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record PlanVersionView(int version, String billingCycle, String currency, String basePrice,
                                  int minSeats, int maxSeats, Map<String, Object> quota,
                                  String effectiveFrom, String status, String checksum, String publishedAt) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record MeterView(String meterCode, String includedQty, String overagePrice,
                            String aggregation, String resetPeriod, String enforcement,
                            List<TierView> tiers) {
    }

    /** 阶梯价：fromQty（含）到 toQty（不含），toQty 为空表示无上限。 */
    public record TierView(String fromQty, String toQty, String unitPrice) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record UnitView(String unitCode, boolean included, String addonPrice, Integer defaultSeats) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record CreatePlanRequest(String planCode, String planName, String edition, String description,
                                    String productCode) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record VersionRequest(String billingCycle, String currency, String basePrice,
                                 Integer minSeats, Integer maxSeats,
                                 Map<String, Object> quota, Map<String, Object> entitlement,
                                 List<MeterInput> meters, List<UnitInput> units) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record MeterInput(String meterCode, String includedQty, String overagePrice,
                             String aggregation, String resetPeriod, String enforcement,
                             List<TierInput> tiers) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record TierInput(String fromQty, String toQty, String unitPrice) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record UnitInput(String unitCode, Boolean included, String addonPrice, Integer defaultSeats) {
    }

    /**
     * 订阅视图对象，仅承载对外展示字段。
     */
    public record SubscriptionView(String subscriptionId, String tenantId, String productCode,
                                   String planCode, int planVersion, String status, String billingCycle,
                                   int seats, boolean autoRenew, String startAt,
                                   String currentPeriodStart, String currentPeriodEnd,
                                   String trialEndAt, boolean cancelAtPeriodEnd, int revision,
                                   List<SubscriptionItemView> items, List<String> units) {
    }

    /**
     * 订阅项目视图对象，仅承载对外展示字段。
     */
    public record SubscriptionItemView(String itemId, String itemType, String itemCode, String quantity,
                                       String unitPrice, String currency, String effectiveFrom,
                                       String effectiveTo, String status) {
    }

    /**
     * 订阅请求体，字段与契约 schema 一一对应。
     */
    public record CreateSubscriptionRequest(String tenantId, String planCode, Integer planVersion,
                                            Integer trialDays, Integer seats, String billingCycle,
                                            List<String> suites, List<String> requiredUnits,
                                            Boolean autoRenew, String source, String idempotencyKey,
                                            String tenantCode) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record ActivateRequest(String reason) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record ChangePlanRequest(String targetPlanCode, Integer targetPlanVersion,
                                    String effectiveMode, Integer seats, String reason) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record SeatsRequest(Integer seats, String effectiveMode, String reason) {
    }

    /**
     * 项目请求体，字段与契约 schema 一一对应。
     */
    public record ItemRequest(String itemType, String itemCode, Integer quantity, String action,
                              String effectiveMode, String reason) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record LifecycleRequest(String reason) {
    }

    /**
     * 支付请求体，字段与契约 schema 一一对应。
     */
    public record PaymentRequest(String amount, String currency, String method, String referenceNo,
                                 String paidAt, String remark, String attachmentRef) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record InvoiceApplyRequest(String invoiceType, String title, String taxNo, String amount,
                                      String taxAmount, String remark) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record InvoiceIssueRequest(String invoiceNo, String issuedAt, String fileRef) {
    }

    /**
     * 用量请求体，字段与契约 schema 一一对应。
     */
    public record UsageReportRequest(String tenantId, String meterCode, String windowStart,
                                     List<UsageRecord> records) {
    }

    /**
     * 用量记录，作为计费域内部传递的数据载体。
     */
    public record UsageRecord(String dedupKey, String quantity) {
    }

    /**
     * 用量视图对象，仅承载对外展示字段。
     */
    public record UsageResponse(int accepted, int duplicated, int rejected) {
    }

    /**
     * 用量视图对象，仅承载对外展示字段。
     */
    public record UsageView(String meterCode, String quantity, String periodStart, String status,
                            String includedQty, String overageQty) {
    }

    /**
     * 权益请求体，字段与契约 schema 一一对应。
     */
    public record EntitlementCheckRequest(String tenantId, List<String> requiredUnits) {
    }

    /**
     * 权益视图对象，仅承载对外展示字段。
     */
    public record EntitlementCheckResponse(String tenantId, String planCode, String status,
                                           boolean covered, List<String> missingUnits) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record PlanSnapshot(String tenantId, String subscriptionId, String planCode, int planVersion,
                               String subscriptionStatus, int seats, String seatPrice,
                               List<String> units, Map<String, String> features,
                               Map<String, String> quotas, String currentPeriodStart,
                               String currentPeriodEnd, String trialEndAt) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record BillView(String billId, String tenantId, String subscriptionId, String billNo,
                           String periodStart, String periodEnd, String currency, String subtotal,
                           String discount, String taxRate, String taxAmount, String totalAmount,
                           String paidAmount, String status, String dueDate, String issuedAt,
                           String paidAt, boolean usageIncomplete, String remark,
                           List<BillLineView> lines) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record BillLineView(String lineId, String lineType, String itemCode, String description,
                               String quantity, String unitPrice, String amount, String taxRate,
                               String taxAmount, int sortOrder) {
    }

    /**
     * 支付视图对象，仅承载对外展示字段。
     */
    public record PaymentView(String paymentId, String billId, String tenantId, String amount,
                              String currency, String method, String referenceNo, String paidAt,
                              String status, String remark) {
    }

    /**
     * 发票视图对象，仅承载对外展示字段。
     */
    public record InvoiceView(String invoiceId, String tenantId, String billId, String invoiceNo,
                              String invoiceCode, String invoiceType, String title, String taxNo,
                              String amount, String taxAmount, String totalAmount, String status,
                              String appliedAt, String issuedAt, String sentAt, String fileRef,
                              String remark, String redFlushOf, String source, String failureReason) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record InvoiceSubmitRequest(String remark) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record RedFlushRequest(String reason) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record AdjustmentRequest(String adjustmentType, String targetPlanCode,
                                    Integer targetPlanVersion, Integer seats, String reason,
                                    String effectiveAt, String idempotencyKey) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record AdjustmentLineView(String lineId, String lineType, String description,
                                     String quantity, String unitPrice, String amount,
                                     String taxRate, String taxAmount, int sortOrder) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record AdjustmentView(String adjustmentId, String tenantId, String subscriptionId,
                                 String adjustmentNo, String adjustmentType, String status,
                                 String currency, String creditAmount, String chargeAmount,
                                 String taxAmount, String netAmount, String effectiveAt,
                                 String periodStart, String periodEnd, String billId,
                                 String reason, String createdAt, List<AdjustmentLineView> lines) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record ProrationPreview(String subscriptionId, String currency, String effectiveAt,
                                   String periodStart, String periodEnd, int totalDays,
                                   int remainingDays, String currentRecurring,
                                   String targetRecurring, String creditAmount,
                                   String chargeAmount, String taxAmount, String netAmount) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record RefundRequest(String amount, String channel, String reason, String referenceNo,
                                String idempotencyKey) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record RefundSettleRequest(String referenceNo, String remark) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record RefundView(String refundId, String tenantId, String subscriptionId,
                             String adjustmentId, String billId, String refundNo, String channel,
                             String amount, String currency, String status, String reason,
                             String referenceNo, String requestedAt, String approvedAt,
                             String paidAt) {
    }

    /**
     * 支付订单请求体，字段与契约 schema 一一对应。
     */
    public record PaymentOrderRequest(String channel, String amount, String subject, String expireAt,
                                      String idempotencyKey) {
    }

    /**
     * 支付订单视图对象，仅承载对外展示字段。
     */
    public record PaymentOrderView(String orderId, String tenantId, String billId, String channel,
                                   String mode, String amount, String currency, String status,
                                   String payUrl, String instruction, String expireAt,
                                   String createdAt) {
    }

    /**
     * 支付记录，作为计费域内部传递的数据载体。
     */
    public record PaymentCallbackResult(String callbackId, String orderId, String status,
                                        String message) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record ReconciliationView(String reconciliationId, String channel, String billDate,
                                     int statementCount, int matchedCount, int onlyLocalCount,
                                     int onlyChannelCount, int mismatchCount, String status,
                                     String detail) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record QuotaView(String tenantId, String planCode, Map<String, String> quotas,
                            Map<String, String> used, Map<String, String> remaining) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record QuotaCheckRequest(String tenantId, String quotaKey, String requested) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record QuotaCheckResponse(String tenantId, String quotaKey, String limit, String used,
                                     String requested, boolean allowed, String remaining) {
    }

    /**
     * 计费请求体，字段与契约 schema 一一对应。
     */
    public record QuotaConsumeRequest(String tenantId, String quotaKey, String quantity,
                                      String dedupKey, String occurredAt) {
    }

    /**
     * 计费视图对象，仅承载对外展示字段。
     */
    public record QuotaConsumeResponse(String tenantId, String quotaKey, String consumed,
                                       String used, boolean allowed) {
    }

    /**
     * 分页记录，作为计费域内部传递的数据载体。
     */
    public record PageResult<T>(List<T> items, long total, int page, int size, int pages) {
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String money(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(4, RoundingMode.HALF_UP).toPlainString();
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String qty(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.stripTrailingZeros().toPlainString();
    }

    /**
     * 处理相关数据，入参依次为instant 入参。
     *
     * @param instant instant 入参
     *
     * @return 相关数据
     */
    public static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    /**
     * 处理相关数据，入参依次为timestamp 入参。
     *
     * @param timestamp timestamp 入参
     *
     * @return 相关数据
     */
    public static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    /**
     * 处理相关数据，入参依次为value 入参、fallback 入参。
     *
     * @param value value 入参
     *
     * @param fallback fallback 入参
     *
     * @return 相关数据
     */
    public static Instant instant(String value, Instant fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return Instant.parse(value);
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static Instant localDateStart(String value) {
        return LocalDate.parse(value).atStartOfDay().toInstant(ZoneOffset.UTC);
    }
}
