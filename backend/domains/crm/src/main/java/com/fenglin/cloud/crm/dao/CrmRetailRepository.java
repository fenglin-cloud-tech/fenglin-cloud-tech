package com.fenglin.cloud.crm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 零售 P0 持久化行模型与结果集映射：字段与 V9__retail_pos.sql 一一对应。
 */
public final class CrmRetailRepository {

    private CrmRetailRepository() {
    }

    /**
     * StoreRow 行模型。
     */
    public record StoreRow(String id, String storeNo, String name, String region, String address,
                           String contactName, String contactPhone, String status, String remark,
                           Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * RegisterRow 行模型。
     */
    public record RegisterRow(String id, String storeId, String registerNo, String name, String status,
                              String remark, Timestamp createdAt) {
    }

    /**
     * ShiftRow 行模型。
     */
    public record ShiftRow(String id, String shiftNo, String storeId, String storeName, String registerId,
                           String registerNo, String cashierId, String cashierName, String status,
                           BigDecimal openingCash, BigDecimal cashSales, BigDecimal cashRefunds,
                           BigDecimal expectedCash, BigDecimal countedCash, BigDecimal differenceAmount,
                           int orderCount, Timestamp openedAt, Timestamp closedAt, String closedBy,
                           String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PosOrderRow 行模型。
     */
    public record PosOrderRow(String id, String orderNo, String clientOrderNo, String storeId,
                              String storeName, String registerId, String shiftId, String memberId,
                              String memberName, String status, String salesChannel, boolean offline,
                              BigDecimal subtotalAmount, BigDecimal discountAmount,
                              BigDecimal promotionDiscountAmount, BigDecimal totalAmount,
                              BigDecimal paidAmount, BigDecimal refundedAmount, String currency,
                              Timestamp occurredAt, Timestamp paidAt, Timestamp syncedAt,
                              String cancelReason, String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PosLineRow 行模型。
     */
    public record PosLineRow(String id, String orderId, int lineNo, String skuCode, String skuName,
                             String unit, BigDecimal quantity, BigDecimal listPrice, BigDecimal unitPrice,
                             BigDecimal lineAmount, BigDecimal discountAmount,
                             BigDecimal promotionDiscountAmount, BigDecimal netAmount,
                             BigDecimal refundedQuantity, BigDecimal refundedAmount, String remark,
                             Timestamp createdAt) {
    }

    /**
     * PosPaymentRow 行模型。
     */
    public record PosPaymentRow(String id, String orderId, String paymentNo, String method,
                                BigDecimal amount, String status, String transactionNo, Timestamp paidAt,
                                BigDecimal refundedAmount, String remark, Timestamp createdAt,
                                Timestamp updatedAt) {
    }

    /**
     * PosRefundRow 行模型。
     */
    public record PosRefundRow(String id, String refundNo, String orderId, String paymentId,
                               BigDecimal amount, String reason, String status, String operatorId,
                               String operatorName, Timestamp refundedAt, Timestamp createdAt) {
    }

    /**
     * PosRefundLineRow 行模型。
     */
    public record PosRefundLineRow(String id, String refundId, String orderLineId, BigDecimal quantity,
                                   BigDecimal amount, Timestamp createdAt) {
    }

    /**
     * DaycloseRow 行模型。
     */
    public record DaycloseRow(String id, String daycloseNo, String storeId, String storeName,
                              LocalDate businessDate, int orderCount, BigDecimal grossAmount,
                              BigDecimal discountAmount, BigDecimal refundAmount, BigDecimal netAmount,
                              BigDecimal cashAmount, BigDecimal nonCashAmount, BigDecimal openingCash,
                              BigDecimal expectedCash, BigDecimal countedCash,
                              BigDecimal differenceAmount, String status, String closedBy,
                              Timestamp closedAt, String remark) {
    }

    /**
     * CampaignRow 行模型。
     */
    public record CampaignRow(String id, String campaignNo, String name, String type, String status,
                              int priority, boolean stackable, String storeId, Timestamp startAt,
                              Timestamp endAt, BigDecimal minAmount, BigDecimal discountRate,
                              BigDecimal reduceAmount, String description, Timestamp createdAt,
                              Timestamp updatedAt) {
    }

    /**
     * PromoRuleRow 行模型。
     */
    public record PromoRuleRow(String id, String campaignId, String skuCode, BigDecimal minQuantity,
                               BigDecimal minAmount, BigDecimal discountRate, BigDecimal reduceAmount) {
    }

    /**
     * AllocationRow 行模型。
     */
    public record AllocationRow(String id, String orderId, String orderLineId, String campaignId,
                                String campaignName, String ruleId, BigDecimal discountAmount) {
    }

    /**
     * ChannelRow 行模型。
     */
    public record ChannelRow(String id, String channelCode, String channelName, String channelType,
                             String status, String remark, Timestamp createdAt) {
    }

    /**
     * OmniOrderRow 行模型。
     */
    public record OmniOrderRow(String id, String omniNo, String externalOrderNo, String channelId,
                               String channelCode, String channelType, String storeId, String status,
                               String memberId, String memberName, String receiverName,
                               String receiverPhone, String receiverAddress, BigDecimal subtotalAmount,
                               BigDecimal discountAmount, BigDecimal totalAmount, String currency,
                               boolean pickupRequired, String pickupCode, String remark,
                               Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * OmniLineRow 行模型。
     */
    public record OmniLineRow(String id, String omniOrderId, int lineNo, String skuCode, String skuName,
                              BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount,
                              BigDecimal fulfilledQuantity, String remark) {
    }

    /**
     * SplitRow 行模型。
     */
    public record SplitRow(String id, String orderId, String splitNo, String storeId, String storeName,
                           String status, BigDecimal totalAmount, Timestamp createdAt) {
    }

    /**
     * FulfillmentRow 行模型。
     */
    public record FulfillmentRow(String id, String orderId, String splitId, String fulfillmentNo,
                                 String storeId, String storeName, String type, String status,
                                 String carrier, String trackingNo, Timestamp fulfilledAt) {
    }

    /**
     * FulfillmentLineRow 行模型。
     */
    public record FulfillmentLineRow(String id, String fulfillmentId, String orderLineId, String skuCode,
                                     BigDecimal quantity) {
    }

    /**
     * PickupRow 行模型。
     */
    public record PickupRow(String id, String orderId, String pickupCode, String status,
                            Timestamp verifiedAt, String verifiedBy, String remark) {
    }

    /**
     * StockRow 行模型。
     */
    public record StockRow(String id, String storeId, String storeName, String skuCode, String skuName,
                           BigDecimal onHandQuantity, BigDecimal reservedQuantity,
                           BigDecimal availableQuantity, BigDecimal soldQuantity, BigDecimal unitCost,
                           Timestamp updatedAt) {
    }

    /**
     * ReconRow 行模型。
     */
    public record ReconRow(String id, String reconNo, String storeId, String storeName,
                           LocalDate businessDate, String status, int lineCount,
                           BigDecimal systemQuantity, BigDecimal channelQuantity,
                           BigDecimal diffQuantity, BigDecimal diffAmount, String remark, String createdBy,
                           Timestamp createdAt, Timestamp confirmedAt, String confirmedBy) {
    }

    /**
     * ReconLineRow 行模型。
     */
    public record ReconLineRow(String id, String reconId, String skuCode, String skuName,
                               BigDecimal systemQuantity, BigDecimal channelQuantity,
                               BigDecimal diffQuantity, BigDecimal unitCost, BigDecimal diffAmount,
                               String reason) {
    }

    public static final RowMapper<StoreRow> STORE_MAPPER = (rs, i) -> new StoreRow(
            rs.getString("id"), rs.getString("store_no"), rs.getString("name"),
            rs.getString("region"), rs.getString("address"), rs.getString("contact_name"),
            rs.getString("contact_phone"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<RegisterRow> REGISTER_MAPPER = (rs, i) -> new RegisterRow(
            rs.getString("id"), rs.getString("store_id"), rs.getString("register_no"),
            rs.getString("name"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<ShiftRow> SHIFT_MAPPER = (rs, i) -> new ShiftRow(
            rs.getString("id"), rs.getString("shift_no"), rs.getString("store_id"),
            rs.getString("store_name"), rs.getString("register_id"), rs.getString("register_no"),
            rs.getString("cashier_id"), rs.getString("cashier_name"), rs.getString("status"),
            rs.getBigDecimal("opening_cash"), rs.getBigDecimal("cash_sales"),
            rs.getBigDecimal("cash_refunds"), rs.getBigDecimal("expected_cash"),
            rs.getBigDecimal("counted_cash"), rs.getBigDecimal("difference_amount"),
            rs.getInt("order_count"), rs.getTimestamp("opened_at"), rs.getTimestamp("closed_at"),
            rs.getString("closed_by"), rs.getString("remark"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<PosOrderRow> POS_ORDER_MAPPER = (rs, i) -> new PosOrderRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("client_order_no"),
            rs.getString("store_id"), rs.getString("store_name"), rs.getString("register_id"),
            rs.getString("shift_id"), rs.getString("member_id"), rs.getString("member_name"),
            rs.getString("status"), rs.getString("sales_channel"), rs.getBoolean("offline_flag"),
            rs.getBigDecimal("subtotal_amount"), rs.getBigDecimal("discount_amount"),
            rs.getBigDecimal("promotion_discount_amount"), rs.getBigDecimal("total_amount"),
            rs.getBigDecimal("paid_amount"), rs.getBigDecimal("refunded_amount"),
            rs.getString("currency"), rs.getTimestamp("occurred_at"), rs.getTimestamp("paid_at"),
            rs.getTimestamp("synced_at"), rs.getString("cancel_reason"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<PosLineRow> POS_LINE_MAPPER = (rs, i) -> new PosLineRow(
            rs.getString("id"), rs.getString("order_id"), rs.getInt("line_no"),
            rs.getString("sku_code"), rs.getString("sku_name"), rs.getString("unit"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("list_price"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("line_amount"),
            rs.getBigDecimal("discount_amount"), rs.getBigDecimal("promotion_discount_amount"),
            rs.getBigDecimal("net_amount"), rs.getBigDecimal("refunded_quantity"),
            rs.getBigDecimal("refunded_amount"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<PosPaymentRow> POS_PAYMENT_MAPPER = (rs, i) -> new PosPaymentRow(
            rs.getString("id"), rs.getString("order_id"), rs.getString("payment_no"),
            rs.getString("method"), rs.getBigDecimal("amount"), rs.getString("status"),
            rs.getString("transaction_no"), rs.getTimestamp("paid_at"),
            rs.getBigDecimal("refunded_amount"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<PosRefundRow> POS_REFUND_MAPPER = (rs, i) -> new PosRefundRow(
            rs.getString("id"), rs.getString("refund_no"), rs.getString("order_id"),
            rs.getString("payment_id"), rs.getBigDecimal("amount"), rs.getString("reason"),
            rs.getString("status"), rs.getString("operator_id"), rs.getString("operator_name"),
            rs.getTimestamp("refunded_at"), rs.getTimestamp("created_at"));

    public static final RowMapper<PosRefundLineRow> POS_REFUND_LINE_MAPPER = (rs, i) ->
            new PosRefundLineRow(rs.getString("id"), rs.getString("refund_id"),
                    rs.getString("order_line_id"), rs.getBigDecimal("quantity"),
                    rs.getBigDecimal("amount"), rs.getTimestamp("created_at"));

    public static final RowMapper<DaycloseRow> DAYCLOSE_MAPPER = (rs, i) -> new DaycloseRow(
            rs.getString("id"), rs.getString("dayclose_no"), rs.getString("store_id"),
            rs.getString("store_name"), localDate(rs, "business_date"), rs.getInt("order_count"),
            rs.getBigDecimal("gross_amount"), rs.getBigDecimal("discount_amount"),
            rs.getBigDecimal("refund_amount"), rs.getBigDecimal("net_amount"),
            rs.getBigDecimal("cash_amount"), rs.getBigDecimal("non_cash_amount"),
            rs.getBigDecimal("opening_cash"), rs.getBigDecimal("expected_cash"),
            rs.getBigDecimal("counted_cash"), rs.getBigDecimal("difference_amount"),
            rs.getString("status"), rs.getString("closed_by"), rs.getTimestamp("closed_at"),
            rs.getString("remark"));

    public static final RowMapper<CampaignRow> CAMPAIGN_MAPPER = (rs, i) -> new CampaignRow(
            rs.getString("id"), rs.getString("campaign_no"), rs.getString("name"),
            rs.getString("type"), rs.getString("status"), rs.getInt("priority"),
            rs.getBoolean("stackable"), rs.getString("store_id"), rs.getTimestamp("start_at"),
            rs.getTimestamp("end_at"), rs.getBigDecimal("min_amount"),
            rs.getBigDecimal("discount_rate"), rs.getBigDecimal("reduce_amount"),
            rs.getString("description"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<PromoRuleRow> PROMO_RULE_MAPPER = (rs, i) -> new PromoRuleRow(
            rs.getString("id"), rs.getString("campaign_id"), rs.getString("sku_code"),
            rs.getBigDecimal("min_quantity"), rs.getBigDecimal("min_amount"),
            rs.getBigDecimal("discount_rate"), rs.getBigDecimal("reduce_amount"));

    public static final RowMapper<AllocationRow> ALLOCATION_MAPPER = (rs, i) -> new AllocationRow(
            rs.getString("id"), rs.getString("order_id"), rs.getString("order_line_id"),
            rs.getString("campaign_id"), rs.getString("campaign_name"), rs.getString("rule_id"),
            rs.getBigDecimal("discount_amount"));

    public static final RowMapper<ChannelRow> CHANNEL_MAPPER = (rs, i) -> new ChannelRow(
            rs.getString("id"), rs.getString("channel_code"), rs.getString("channel_name"),
            rs.getString("channel_type"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<OmniOrderRow> OMNI_ORDER_MAPPER = (rs, i) -> new OmniOrderRow(
            rs.getString("id"), rs.getString("omni_no"), rs.getString("external_order_no"),
            rs.getString("channel_id"), rs.getString("channel_code"), rs.getString("channel_type"),
            rs.getString("store_id"), rs.getString("status"), rs.getString("member_id"),
            rs.getString("member_name"), rs.getString("receiver_name"),
            rs.getString("receiver_phone"), rs.getString("receiver_address"),
            rs.getBigDecimal("subtotal_amount"), rs.getBigDecimal("discount_amount"),
            rs.getBigDecimal("total_amount"), rs.getString("currency"),
            rs.getBoolean("pickup_required"), rs.getString("pickup_code"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<OmniLineRow> OMNI_LINE_MAPPER = (rs, i) -> new OmniLineRow(
            rs.getString("id"), rs.getString("omni_order_id"), rs.getInt("line_no"),
            rs.getString("sku_code"), rs.getString("sku_name"), rs.getBigDecimal("quantity"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
            rs.getBigDecimal("fulfilled_quantity"), rs.getString("remark"));

    public static final RowMapper<SplitRow> SPLIT_MAPPER = (rs, i) -> new SplitRow(
            rs.getString("id"), rs.getString("order_id"), rs.getString("split_no"),
            rs.getString("store_id"), rs.getString("store_name"), rs.getString("status"),
            rs.getBigDecimal("total_amount"), rs.getTimestamp("created_at"));

    public static final RowMapper<FulfillmentRow> FULFILLMENT_MAPPER = (rs, i) -> new FulfillmentRow(
            rs.getString("id"), rs.getString("order_id"), rs.getString("split_id"),
            rs.getString("fulfillment_no"), rs.getString("store_id"), rs.getString("store_name"),
            rs.getString("type"), rs.getString("status"), rs.getString("carrier"),
            rs.getString("tracking_no"), rs.getTimestamp("fulfilled_at"));

    public static final RowMapper<FulfillmentLineRow> FULFILLMENT_LINE_MAPPER = (rs, i) ->
            new FulfillmentLineRow(rs.getString("id"), rs.getString("fulfillment_id"),
                    rs.getString("order_line_id"), rs.getString("sku_code"),
                    rs.getBigDecimal("quantity"));

    public static final RowMapper<PickupRow> PICKUP_MAPPER = (rs, i) -> new PickupRow(
            rs.getString("id"), rs.getString("order_id"), rs.getString("pickup_code"),
            rs.getString("status"), rs.getTimestamp("verified_at"), rs.getString("verified_by"),
            rs.getString("remark"));

    public static final RowMapper<StockRow> STOCK_MAPPER = (rs, i) -> new StockRow(
            rs.getString("id"), rs.getString("store_id"), rs.getString("store_name"),
            rs.getString("sku_code"), rs.getString("sku_name"),
            rs.getBigDecimal("on_hand_quantity"), rs.getBigDecimal("reserved_quantity"),
            rs.getBigDecimal("available_quantity"), rs.getBigDecimal("sold_quantity"),
            rs.getBigDecimal("unit_cost"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ReconRow> RECON_MAPPER = (rs, i) -> new ReconRow(
            rs.getString("id"), rs.getString("recon_no"), rs.getString("store_id"),
            rs.getString("store_name"), localDate(rs, "business_date"), rs.getString("status"),
            rs.getInt("line_count"), rs.getBigDecimal("system_quantity"),
            rs.getBigDecimal("channel_quantity"), rs.getBigDecimal("diff_quantity"),
            rs.getBigDecimal("diff_amount"), rs.getString("remark"), rs.getString("created_by"),
            rs.getTimestamp("created_at"), rs.getTimestamp("confirmed_at"),
            rs.getString("confirmed_by"));

    public static final RowMapper<ReconLineRow> RECON_LINE_MAPPER = (rs, i) -> new ReconLineRow(
            rs.getString("id"), rs.getString("recon_id"), rs.getString("sku_code"),
            rs.getString("sku_name"), rs.getBigDecimal("system_quantity"),
            rs.getBigDecimal("channel_quantity"), rs.getBigDecimal("diff_quantity"),
            rs.getBigDecimal("unit_cost"), rs.getBigDecimal("diff_amount"),
            rs.getString("reason"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }
}
