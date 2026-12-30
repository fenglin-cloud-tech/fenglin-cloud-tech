package com.fenglin.cloud.crm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 订单与履约持久化行模型与结果集映射：字段与 V4__order_member.sql 一一对应。
 */
public final class CrmOrderRepository {

    private CrmOrderRepository() {
    }

    /**
     * OrderRow 行模型。
     */
    public record OrderRow(String id, String orderNo, String name, String sourceType, String quoteId,
                           String contractId, String accountId, String accountName, LocalDate orderDate,
                           String currency, BigDecimal subtotalAmount, BigDecimal discountAmount,
                           BigDecimal totalAmount, String status, String paymentStatus,
                           BigDecimal paidAmount, BigDecimal invoicedAmount, String invoiceStatus,
                           Timestamp confirmedAt, String confirmedBy,
                           Timestamp allocatedAt, Timestamp shippedAt,
                           Timestamp receivedAt, Timestamp closedAt, String cancelReason,
                           String ownerId, String ownerName, String remark, int allocateRevision,
                           String createdBy, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * OrderLineRow 行模型。
     */
    public record OrderLineRow(String id, String orderId, int lineNo, String productCode,
                               String productName, String spec, String unit, BigDecimal quantity,
                               BigDecimal listPrice, BigDecimal unitPrice, BigDecimal amount,
                               BigDecimal allocatedQuantity, String warehouseId, String warehouseName,
                               BigDecimal shippedQuantity, BigDecimal receivedQuantity,
                               BigDecimal returnedQuantity, String remark) {
    }

    /**
     * ShipmentRow 行模型。
     */
    public record ShipmentRow(String id, String shipmentNo, String orderId, String status,
                              String warehouseId, String warehouseName, String carrier, String trackingNo,
                              Timestamp shippedAt, String shippedBy,
                              Timestamp receivedAt, String receivedBy, String receiverName,
                              String remark) {
    }

    /**
     * ShipmentLineRow 行模型。
     */
    public record ShipmentLineRow(String id, String orderLineId, String productCode, String productName,
                                  BigDecimal quantity) {
    }

    /**
     * ReturnRow 行模型。
     */
    public record ReturnRow(String id, String returnNo, String orderId, String shipmentId, String reason,
                            String status, BigDecimal quantity, BigDecimal amount,
                            Timestamp createdAt) {
    }

    /**
     * ReturnLineRow 行模型。
     */
    public record ReturnLineRow(String id, String orderLineId, String productCode, String productName,
                                BigDecimal quantity, BigDecimal amount) {
    }

    /**
     * PaymentRow 行模型。
     */
    public record PaymentRow(String id, String paymentNo, BigDecimal amount,
                             Timestamp paidAt, String method, String remark,
                             Timestamp createdAt) {
    }

    /**
     * InvoiceRow 行模型。
     */
    public record InvoiceRow(String id, String invoiceNo, LocalDate invoiceDate, BigDecimal amount,
                             String status, String sourceSystem, String remark,
                             Timestamp createdAt, String finInvoiceId) {
    }

    public static final RowMapper<OrderRow> ORDER_MAPPER = (rs, i) -> new OrderRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("name"),
            rs.getString("source_type"), rs.getString("quote_id"), rs.getString("contract_id"),
            rs.getString("account_id"), rs.getString("account_name"), localDate(rs, "order_date"),
            rs.getString("currency"), rs.getBigDecimal("subtotal_amount"),
            rs.getBigDecimal("discount_amount"), rs.getBigDecimal("total_amount"),
            rs.getString("status"), rs.getString("payment_status"),
            rs.getBigDecimal("paid_amount"), rs.getBigDecimal("invoiced_amount"),
            rs.getString("invoice_status"), rs.getTimestamp("confirmed_at"),
            rs.getString("confirmed_by"), rs.getTimestamp("allocated_at"),
            rs.getTimestamp("shipped_at"), rs.getTimestamp("received_at"),
            rs.getTimestamp("closed_at"), rs.getString("cancel_reason"), rs.getString("owner_id"),
            rs.getString("owner_name"), rs.getString("remark"),
            rs.getInt("allocate_revision"), rs.getString("created_by"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<OrderLineRow> ORDER_LINE_MAPPER = (rs, i) -> new OrderLineRow(
            rs.getString("id"), rs.getString("order_id"), rs.getInt("line_no"),
            rs.getString("product_code"), rs.getString("product_name"), rs.getString("spec"),
            rs.getString("unit"), rs.getBigDecimal("quantity"), rs.getBigDecimal("list_price"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
            rs.getBigDecimal("allocated_quantity"), rs.getString("warehouse_id"),
            rs.getString("warehouse_name"), rs.getBigDecimal("shipped_quantity"),
            rs.getBigDecimal("received_quantity"), rs.getBigDecimal("returned_quantity"),
            rs.getString("remark"));

    public static final RowMapper<ShipmentRow> SHIPMENT_MAPPER = (rs, i) -> new ShipmentRow(
            rs.getString("id"), rs.getString("shipment_no"), rs.getString("order_id"),
            rs.getString("status"), rs.getString("warehouse_id"), rs.getString("warehouse_name"),
            rs.getString("carrier"), rs.getString("tracking_no"), rs.getTimestamp("shipped_at"),
            rs.getString("shipped_by"), rs.getTimestamp("received_at"),
            rs.getString("received_by"), rs.getString("receiver_name"), rs.getString("remark"));

    public static final RowMapper<ShipmentLineRow> SHIPMENT_LINE_MAPPER = (rs, i) -> new ShipmentLineRow(
            rs.getString("id"), rs.getString("order_line_id"), rs.getString("product_code"),
            rs.getString("product_name"), rs.getBigDecimal("quantity"));

    public static final RowMapper<ReturnRow> RETURN_MAPPER = (rs, i) -> new ReturnRow(
            rs.getString("id"), rs.getString("return_no"), rs.getString("order_id"),
            rs.getString("shipment_id"), rs.getString("reason"), rs.getString("status"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("amount"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<ReturnLineRow> RETURN_LINE_MAPPER = (rs, i) -> new ReturnLineRow(
            rs.getString("id"), rs.getString("order_line_id"), rs.getString("product_code"),
            rs.getString("product_name"), rs.getBigDecimal("quantity"),
            rs.getBigDecimal("amount"));

    public static final RowMapper<PaymentRow> PAYMENT_MAPPER = (rs, i) -> new PaymentRow(
            rs.getString("id"), rs.getString("payment_no"), rs.getBigDecimal("amount"),
            rs.getTimestamp("paid_at"), rs.getString("method"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<InvoiceRow> INVOICE_MAPPER = (rs, i) -> new InvoiceRow(
            rs.getString("id"), rs.getString("invoice_no"), localDate(rs, "invoice_date"),
            rs.getBigDecimal("amount"), rs.getString("status"), rs.getString("source_system"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getString("fin_invoice_id"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }
}
