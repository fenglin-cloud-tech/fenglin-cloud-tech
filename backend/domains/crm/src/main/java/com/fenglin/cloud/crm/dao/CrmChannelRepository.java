package com.fenglin.cloud.crm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

import com.fenglin.cloud.crm.service.CrmChannelService;

/**
 * 渠道与经销行模型与结果集映射：字段与 V6__service_channel.sql 一一对应。
 * 业务读写 SQL 位于 {@link CrmChannelService}。
 */
public final class CrmChannelRepository {

    private CrmChannelRepository() {
    }

    /**
     * DealerRow 行模型。
     */
    public record DealerRow(String id, String dealerNo, String name, String shortName, String level,
                            String region, String contactName, String phone, String email, String taxNo,
                            String address, String qualificationNo, BigDecimal creditLimit,
                            String status, String approvedBy, Timestamp approvedAt,
                            String rejectReason, String ownerId, String ownerName, String remark,
                            Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PolicyRow 行模型。
     */
    public record PolicyRow(String id, String policyNo, String name, String dealerLevel,
                            String productCategory, BigDecimal discountRate, BigDecimal minAmount,
                            LocalDate startDate, LocalDate endDate, String status, String remark,
                            Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PolicyPriceRow 行模型。
     */
    public record PolicyPriceRow(String id, String policyId, String productCode, String productName,
                                 BigDecimal listPrice, BigDecimal channelPrice, BigDecimal minPrice,
                                 String remark) {
    }

    /**
     * RebateRuleRow 行模型。
     */
    public record RebateRuleRow(String id, String ruleNo, String name, String dealerLevel, String basis,
                                BigDecimal rebateRate, BigDecimal minAmount, String periodType,
                                LocalDate startDate, LocalDate endDate, String status, String remark,
                                Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * SettlementRow 行模型。
     */
    public record SettlementRow(String id, String settlementNo, String dealerId, String dealerName,
                                String ruleId, String ruleName, String period, LocalDate periodStart,
                                LocalDate periodEnd, BigDecimal orderAmount, BigDecimal rebateRate,
                                BigDecimal rebateAmount, String currency, String status,
                                Timestamp settledAt, String settledBy, String remark,
                                Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ChannelOrderRow 行模型。
     */
    public record ChannelOrderRow(String id, String channelOrderNo, String dealerId, String dealerName,
                                  LocalDate orderDate, String currency, BigDecimal totalAmount,
                                  String status, String crmOrderId, String productSummary, String ownerId,
                                  String ownerName, String remark, Timestamp createdAt,
                                  Timestamp updatedAt) {
    }

    /**
     * InventoryRow 行模型。
     */
    public record InventoryRow(String id, String reportNo, String dealerId, String dealerName,
                               LocalDate reportDate, String productCode, String productName,
                               BigDecimal quantityOnHand, BigDecimal quantityInTransit,
                               BigDecimal quantitySold, String warehouseName, String remark,
                               Timestamp createdAt) {
    }

    public static final RowMapper<DealerRow> DEALER_MAPPER = (rs, i) -> new DealerRow(
            rs.getString("id"), rs.getString("dealer_no"), rs.getString("name"),
            rs.getString("short_name"), rs.getString("level"), rs.getString("region"),
            rs.getString("contact_name"), rs.getString("phone"), rs.getString("email"),
            rs.getString("tax_no"), rs.getString("address"), rs.getString("qualification_no"),
            rs.getBigDecimal("credit_limit"), rs.getString("status"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("reject_reason"),
            rs.getString("owner_id"), rs.getString("owner_name"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<PolicyRow> POLICY_MAPPER = (rs, i) -> new PolicyRow(
            rs.getString("id"), rs.getString("policy_no"), rs.getString("name"),
            rs.getString("dealer_level"), rs.getString("product_category"),
            rs.getBigDecimal("discount_rate"), rs.getBigDecimal("min_amount"),
            localDate(rs, "start_date"), localDate(rs, "end_date"), rs.getString("status"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<PolicyPriceRow> POLICY_PRICE_MAPPER = (rs, i) -> new PolicyPriceRow(
            rs.getString("id"), rs.getString("policy_id"), rs.getString("product_code"),
            rs.getString("product_name"), rs.getBigDecimal("list_price"),
            rs.getBigDecimal("channel_price"), rs.getBigDecimal("min_price"),
            rs.getString("remark"));

    public static final RowMapper<RebateRuleRow> REBATE_RULE_MAPPER = (rs, i) -> new RebateRuleRow(
            rs.getString("id"), rs.getString("rule_no"), rs.getString("name"),
            rs.getString("dealer_level"), rs.getString("basis"), rs.getBigDecimal("rebate_rate"),
            rs.getBigDecimal("min_amount"), rs.getString("period_type"),
            localDate(rs, "start_date"), localDate(rs, "end_date"), rs.getString("status"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<SettlementRow> SETTLEMENT_MAPPER = (rs, i) -> new SettlementRow(
            rs.getString("id"), rs.getString("settlement_no"), rs.getString("dealer_id"),
            rs.getString("dealer_name"), rs.getString("rule_id"), rs.getString("rule_name"),
            rs.getString("period"), localDate(rs, "period_start"), localDate(rs, "period_end"),
            rs.getBigDecimal("order_amount"), rs.getBigDecimal("rebate_rate"),
            rs.getBigDecimal("rebate_amount"), rs.getString("currency"), rs.getString("status"),
            rs.getTimestamp("settled_at"), rs.getString("settled_by"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ChannelOrderRow> CHANNEL_ORDER_MAPPER = (rs, i) -> new ChannelOrderRow(
            rs.getString("id"), rs.getString("channel_order_no"), rs.getString("dealer_id"),
            rs.getString("dealer_name"), localDate(rs, "order_date"), rs.getString("currency"),
            rs.getBigDecimal("total_amount"), rs.getString("status"), rs.getString("crm_order_id"),
            rs.getString("product_summary"), rs.getString("owner_id"), rs.getString("owner_name"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<InventoryRow> INVENTORY_MAPPER = (rs, i) -> new InventoryRow(
            rs.getString("id"), rs.getString("report_no"), rs.getString("dealer_id"),
            rs.getString("dealer_name"), localDate(rs, "report_date"),
            rs.getString("product_code"), rs.getString("product_name"),
            rs.getBigDecimal("quantity_on_hand"), rs.getBigDecimal("quantity_in_transit"),
            rs.getBigDecimal("quantity_sold"), rs.getString("warehouse_name"),
            rs.getString("remark"), rs.getTimestamp("created_at"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }
}
