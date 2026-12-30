package com.fenglin.cloud.crm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 零售 P0 接口数据传输对象：门店与收银台、班次与交班、POS 收银、促销价格、
 * 全渠道订单与门店库存对账。字段口径与 ecosystem/contracts/openapi/crm.yaml 一致。
 * 金额 BigDecimal（DECIMAL(20,2)），数量/单价 BigDecimal（DECIMAL(20,4)）。
 */
public final class CrmRetailDtos {

    private CrmRetailDtos() {
    }

    // ---------------------------------------------------------------- 门店与收银台

    /**
     * 存储请求体，字段与契约 schema 一一对应。
     */
    public record StoreRequest(String storeNo, @NotBlank String name, String region, String address,
                               String contactName, String contactPhone, String status, String remark) {
    }

    /**
     * 存储记录，作为客户关系域内部传递的数据载体。
     */
    public record Store(String id, String storeNo, String name, String region, String address,
                        String contactName, String contactPhone, String status, String statusLabel,
                        String remark, int registerCount, String createdAt, String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record RegisterRequest(@NotBlank String registerNo, @NotBlank String name, String status, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Register(String id, String storeId, String registerNo, String name, String status,
                           String statusLabel, String remark, String createdAt) {
    }

    // ---------------------------------------------------------------- 班次与日结

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ShiftRequest(@NotBlank String storeId, @NotBlank String registerId, String cashierId,
                               String cashierName, BigDecimal openingCash, String remark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ShiftCloseRequest(@NotBlank String shiftId, BigDecimal countedCash, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Shift(String id, String shiftNo, String storeId, String storeName,
                        String registerId, String registerNo, String cashierId, String cashierName,
                        String status, String statusLabel, BigDecimal openingCash,
                        BigDecimal cashSales, BigDecimal cashRefunds, BigDecimal expectedCash,
                        BigDecimal countedCash, BigDecimal differenceAmount, int orderCount,
                        String openedAt, String closedAt, String closedBy, String remark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record DaycloseRequest(@NotBlank String storeId, String businessDate, BigDecimal countedCash,
                                  String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Dayclose(String id, String daycloseNo, String storeId, String storeName,
                           String businessDate, int orderCount, BigDecimal grossAmount,
                           BigDecimal discountAmount, BigDecimal refundAmount, BigDecimal netAmount,
                           BigDecimal cashAmount, BigDecimal nonCashAmount, BigDecimal openingCash,
                           BigDecimal expectedCash, BigDecimal countedCash,
                           BigDecimal differenceAmount, String status, String closedBy,
                           String closedAt, String remark) {
    }

    // ---------------------------------------------------------------- POS 订单

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PosLineInput(String skuCode, String skuName, String unit, BigDecimal quantity,
                               BigDecimal listPrice, BigDecimal unitPrice, String remark) {
    }

    /**
     * 支付记录，作为客户关系域内部传递的数据载体。
     */
    public record PosPaymentInput(String paymentNo, String method, BigDecimal amount,
                                  String transactionNo, String paidAt, String remark) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record PosOrderRequest(String clientOrderNo, @NotBlank String storeId, @NotBlank String registerId,
                                  String shiftId, String memberId, String memberName,
                                  String salesChannel, Boolean offline, String occurredAt,
                                  BigDecimal discountAmount, Boolean autoPricing,
                                  List<String> promotionIds, String remark,
                                  List<PosLineInput> lines, List<PosPaymentInput> payments) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PosAllocation(String campaignId, String campaignName, String ruleId,
                                BigDecimal discountAmount) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record PosOrderLine(String id, int lineNo, String skuCode, String skuName, String unit,
                               BigDecimal quantity, BigDecimal listPrice, BigDecimal unitPrice,
                               BigDecimal lineAmount, BigDecimal discountAmount,
                               BigDecimal promotionDiscountAmount, BigDecimal netAmount,
                               BigDecimal refundedQuantity, BigDecimal refundedAmount,
                               String remark, List<PosAllocation> allocations) {
    }

    /**
     * 支付记录，作为客户关系域内部传递的数据载体。
     */
    public record PosPayment(String id, String paymentNo, String method, String methodLabel,
                             BigDecimal amount, String status, String statusLabel,
                             String transactionNo, String paidAt, BigDecimal refundedAmount,
                             String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PosRefundLine(String id, String orderLineId, String skuCode, String skuName,
                                BigDecimal quantity, BigDecimal amount) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PosRefund(String id, String refundNo, String orderId, String paymentId,
                            BigDecimal amount, String reason, String status, String operatorId,
                            String operatorName, String refundedAt, List<PosRefundLine> lines) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record PosOrder(String id, String orderNo, String clientOrderNo, String storeId,
                           String storeName, String registerId, String shiftId, String memberId,
                           String memberName, String status, String statusLabel,
                           String salesChannel, String salesChannelLabel, boolean offline,
                           BigDecimal subtotalAmount, BigDecimal discountAmount,
                           BigDecimal promotionDiscountAmount, BigDecimal totalAmount,
                           BigDecimal paidAmount, BigDecimal refundedAmount, String currency,
                           String occurredAt, String paidAt, String syncedAt, String remark,
                           List<PosOrderLine> lines, List<PosPayment> payments,
                           List<PosRefund> refunds, String createdAt, String updatedAt) {
    }

    /**
     * 订单分页记录，作为客户关系域内部传递的数据载体。
     */
    public record PosOrderPage(List<PosOrder> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record PosRefundRequest(String refundNo, String paymentId, @NotBlank String reason,
                                   List<PosRefundLineInput> lines) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PosRefundLineInput(String orderLineId, BigDecimal quantity) {
    }

    // ---------------------------------------------------------------- 促销与价格

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PromotionRuleInput(String skuCode, BigDecimal minQuantity,
                                     BigDecimal minAmount, BigDecimal discountRate,
                                     BigDecimal reduceAmount) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record PromotionRequest(String campaignNo, @NotBlank String name, String type, Integer priority,
                                   Boolean stackable, String storeId, String startAt, String endAt,
                                   BigDecimal minAmount, BigDecimal discountRate,
                                   BigDecimal reduceAmount, String description,
                                   List<PromotionRuleInput> rules) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PromotionRule(String id, String skuCode, BigDecimal minQuantity,
                                BigDecimal minAmount, BigDecimal discountRate,
                                BigDecimal reduceAmount) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Promotion(String id, String campaignNo, String name, String type,
                            String typeLabel, String status, String statusLabel, int priority,
                            boolean stackable, String storeId, String startAt, String endAt,
                            BigDecimal minAmount, BigDecimal discountRate, BigDecimal reduceAmount,
                            String description, List<PromotionRule> rules, String createdAt,
                            String updatedAt) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PriceLineInput(String skuCode, String skuName, BigDecimal quantity,
                                 BigDecimal unitPrice, BigDecimal listPrice) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record PriceCalcRequest(String storeId, String memberId, String at,
                                   List<PriceLineInput> lines) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PriceAllocation(String campaignId, String campaignName, String ruleId,
                                  BigDecimal discountAmount) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PriceLineResult(String skuCode, String skuName, BigDecimal quantity,
                                  BigDecimal unitPrice, BigDecimal lineAmount,
                                  BigDecimal discountAmount, BigDecimal netAmount,
                                  List<PriceAllocation> allocations) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PriceCalcResult(String storeId, String memberId, BigDecimal subtotalAmount,
                                  BigDecimal discountAmount, BigDecimal totalAmount,
                                  String currency, List<PriceLineResult> lines,
                                  List<String> appliedCampaignIds) {
    }

    // ---------------------------------------------------------------- 全渠道订单

    /**
     * 渠道请求体，字段与契约 schema 一一对应。
     */
    public record ChannelRequest(@NotBlank String channelCode, @NotBlank String channelName, String channelType,
                                 String status, String remark) {
    }

    /**
     * 渠道记录，作为客户关系域内部传递的数据载体。
     */
    public record Channel(String id, String channelCode, String channelName, String channelType,
                          String channelTypeLabel, String status, String statusLabel,
                          String remark, String createdAt) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniLineInput(String skuCode, String skuName, BigDecimal quantity,
                                BigDecimal unitPrice, String remark) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record OmniOrderRequest(@NotBlank String externalOrderNo, @NotBlank String channelCode, String memberId,
                                   String memberName, String receiverName, String receiverPhone,
                                   String receiverAddress, Boolean pickupRequired, String storeId,
                                   String remark, List<OmniLineInput> lines) {
    }

    /**
     * 路由请求体，字段与契约 schema 一一对应。
     */
    public record OmniRouteRequest(String storeId, String strategy) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniSplitLineInput(String orderLineId, BigDecimal quantity) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniSplitInput(String storeId, List<OmniSplitLineInput> lines) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record OmniSplitRequest(List<OmniSplitInput> splits) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniOrderLine(String id, int lineNo, String skuCode, String skuName,
                                BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount,
                                BigDecimal fulfilledQuantity, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniFulfillmentLine(String id, String orderLineId, String skuCode,
                                      BigDecimal quantity) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniFulfillment(String id, String fulfillmentNo, String orderId, String splitId,
                                  String storeId, String storeName, String type, String typeLabel,
                                  String status, String statusLabel, String carrier,
                                  String trackingNo, String fulfilledAt,
                                  List<OmniFulfillmentLine> lines) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniSplit(String id, String splitNo, String orderId, String storeId,
                            String storeName, String status, String statusLabel,
                            BigDecimal totalAmount, List<OmniFulfillment> fulfillments) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniPickup(String id, String pickupCode, String status, String statusLabel,
                             String verifiedAt, String verifiedBy, String remark) {
    }

    /**
     * 订单记录，作为客户关系域内部传递的数据载体。
     */
    public record OmniOrder(String id, String omniNo, String externalOrderNo, String channelId,
                            String channelCode, String channelType, String channelTypeLabel,
                            String storeId, String status, String statusLabel, String memberId,
                            String memberName, String receiverName, String receiverPhone,
                            String receiverAddress, BigDecimal subtotalAmount,
                            BigDecimal discountAmount, BigDecimal totalAmount, String currency,
                            boolean pickupRequired, String pickupCode, String remark,
                            List<OmniOrderLine> lines, List<OmniSplit> splits,
                            OmniPickup pickup, String createdAt, String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record FulfillRequest(String carrier, String trackingNo, String remark) {
    }

    // ---------------------------------------------------------------- 门店库存与对账

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record StockRequest(@NotBlank String storeId, @NotBlank String skuCode, String skuName,
                               BigDecimal onHandQuantity, BigDecimal unitCost) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Stock(String id, String storeId, String storeName, String skuCode,
                        String skuName, BigDecimal onHandQuantity, BigDecimal reservedQuantity,
                        BigDecimal availableQuantity, BigDecimal soldQuantity, BigDecimal unitCost,
                        String updatedAt) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record ReconLineInput(String skuCode, String skuName, BigDecimal channelQuantity,
                                 BigDecimal unitCost, String reason) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ReconRequest(@NotBlank String storeId, String businessDate, String remark,
                               Boolean applyAdjustment, List<ReconLineInput> lines) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record ReconLine(String id, String skuCode, String skuName, BigDecimal systemQuantity,
                            BigDecimal channelQuantity, BigDecimal diffQuantity,
                            BigDecimal unitCost, BigDecimal diffAmount, String reason) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Recon(String id, String reconNo, String storeId, String storeName,
                        String businessDate, String status, String statusLabel, int lineCount,
                        BigDecimal systemQuantity, BigDecimal channelQuantity,
                        BigDecimal diffQuantity, BigDecimal diffAmount, String remark,
                        String createdBy, String createdAt, String confirmedAt,
                        String confirmedBy, List<ReconLine> lines) {
    }
}
