package com.fenglin.cloud.scm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 供应链持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 * 业务读写 SQL 位于各领域服务，此处只保留跨服务复用的行记录与映射器。
 */
public final class ScmRepository {

    private ScmRepository() {
    }

    /**
     * SupplierCategoryRow 行模型。
     */
    public record SupplierCategoryRow(String id, String code, String name, String status, int sortOrder,
                               int supplierCount) {
    }

    /**
     * SupplierRow 行模型。
     */
    public record SupplierRow(String id, String code, String name, String categoryId, String categoryCode,
                       String categoryName, String level, String status, String taxNo,
                       String contactName, String contactPhone, String contactEmail, String address,
                       String bankName, String bankAccount, String paymentTerms, String currency,
                       String remark, String createdBy, String submittedBy, Timestamp submittedAt,
                       String approvedBy, Timestamp approvedAt, String rejectReason,
                       String freezeReason, String blacklistReason, Timestamp createdAt,
                       Timestamp updatedAt) {
    }

    /**
     * QualificationRow 行模型。
     */
    public record QualificationRow(String id, String supplierId, String type, String name, String fileRef,
                            String fileName, LocalDate issuedAt, LocalDate expiresAt, String status,
                            String remark, Timestamp createdAt) {
    }

    /**
     * EvaluationRow 行模型。
     */
    public record EvaluationRow(String id, String supplierId, String periodNo, BigDecimal deliveryScore,
                         BigDecimal qualityScore, BigDecimal priceScore, BigDecimal serviceScore,
                         BigDecimal totalScore, String grade, String evaluator, Timestamp evaluatedAt,
                         String remark) {
    }

    /**
     * RequisitionRow 行模型。
     */
    public record RequisitionRow(String id, String requisitionNo, String title, String departmentId,
                          String departmentName, String applicant, LocalDate requiredDate,
                          String status, String currency, BigDecimal totalAmount, String remark,
                          String submittedBy, Timestamp submittedAt, String approvedBy,
                          Timestamp approvedAt, String rejectReason, Timestamp createdAt,
                          Timestamp updatedAt) {
    }

    /**
     * RequisitionLineRow 行模型。
     */
    public record RequisitionLineRow(String id, String requisitionId, int lineNo, String materialId,
                              String materialCode, String materialName, String spec, String unit,
                              BigDecimal quantity, BigDecimal estimatedUnitPrice, BigDecimal amount,
                              String remark) {
    }

    /**
     * RfqRow 行模型。
     */
    public record RfqRow(String id, String rfqNo, String requisitionId, String title, String status,
                  LocalDate deadline, String buyer, String awardedSupplierId,
                  String awardedSupplierName, String awardedQuoteId, String remark,
                  Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * QuoteRow 行模型。
     */
    public record QuoteRow(String id, String rfqId, String supplierId, String supplierName, String quoteNo,
                    int leadDays, LocalDate validUntil, BigDecimal totalAmount, boolean selected,
                    String status, String remark, Timestamp createdAt) {
    }

    /**
     * QuoteLineRow 行模型。
     */
    public record QuoteLineRow(String id, String quoteId, String materialId, String materialCode,
                        String materialName, String unit, BigDecimal quantity, BigDecimal unitPrice,
                        BigDecimal amount) {
    }

    /**
     * OrderRow 行模型。
     */
    public record OrderRow(String id, String orderNo, String requisitionId, String rfqId, String supplierId,
                    String supplierCode, String supplierName, String contractId, LocalDate orderDate,
                    LocalDate expectedDate, String status, String currency, BigDecimal amountNet,
                    BigDecimal taxAmount, BigDecimal totalAmount, String paymentTerms, String remark,
                    String submittedBy, Timestamp submittedAt, String approvedBy,
                    Timestamp approvedAt, String cancelReason, Timestamp createdAt,
                    Timestamp updatedAt) {
    }

    /**
     * OrderLineRow 行模型。
     */
    public record OrderLineRow(String id, String orderId, int lineNo, String materialId,
                        String materialCode, String materialName, String spec, String unit,
                        BigDecimal quantity, BigDecimal receivedQuantity, BigDecimal unitPrice,
                        BigDecimal amount) {
    }

    /**
     * ReceiptRow 行模型。
     */
    public record ReceiptRow(String id, String receiptNo, String type, String status, String orderId,
                      String orderNo, String supplierId, String supplierName, String warehouseId,
                      LocalDate receiptDate, BigDecimal totalAmount, String operator, String remark,
                      Timestamp createdAt, Timestamp confirmedAt) {
    }

    /**
     * ReceiptLineRow 行模型。
     */
    public record ReceiptLineRow(String id, String receiptId, String orderLineId, String materialId,
                          String materialCode, String materialName, String unit, BigDecimal quantity,
                          BigDecimal unitPrice, BigDecimal amount, String batchNo,
                          String locationId, String remark) {
    }

    /**
     * PriceRow 行模型。
     */
    public record PriceRow(String id, String materialId, String materialCode, String materialName,
                    String supplierId, String supplierName, BigDecimal price, String currency,
                    LocalDate effectiveFrom, LocalDate effectiveTo, String source, String sourceRef,
                    Timestamp createdAt) {
    }

    /**
     * WarehouseRow 行模型。
     */
    public record WarehouseRow(String id, String code, String name, String address, String manager,
                        String status, int locationCount, BigDecimal stockValue, Timestamp createdAt,
                        Timestamp updatedAt) {
    }

    /**
     * LocationRow 行模型。
     */
    public record LocationRow(String id, String warehouseId, String code, String name, String status,
                       Timestamp createdAt) {
    }

    /**
     * MaterialRow 行模型。
     */
    public record MaterialRow(String id, String sku, String name, String spec, String unit, String category,
                       boolean batchManaged, BigDecimal safetyStock, String status, BigDecimal quantity,
                       BigDecimal availableQuantity, BigDecimal avgCost, Timestamp createdAt,
                       Timestamp updatedAt) {
    }

    /**
     * StockRow 行模型。
     */
    public record StockRow(String id, String warehouseId, String warehouseName, String locationId,
                    String locationName, String materialId, String materialCode, String materialName,
                    String unit, String batchNo, BigDecimal quantity, BigDecimal reservedQuantity,
                    BigDecimal avgCost, Timestamp updatedAt) {
    }

    /**
     * MovementRow 行模型。
     */
    public record MovementRow(String id, String movementType, String warehouseId, String warehouseName,
                       String locationId, String locationName, String materialId,
                       String materialCode, String materialName, String unit, String batchNo,
                       BigDecimal quantity, BigDecimal unitCost, BigDecimal amount,
                       BigDecimal balanceAfter, String sourceType, String sourceRef, String operator,
                       Timestamp occurredAt, String remark) {
    }

    /**
     * ReservationRow 行模型。
     */
    public record ReservationRow(String id, String materialId, String materialCode, String materialName,
                          String warehouseId, BigDecimal quantity, BigDecimal consumedQuantity,
                          String status, String sourceType, String sourceRef, String remark,
                          Timestamp expiresAt, Timestamp createdAt) {
    }

    /**
     * StocktakeRow 行模型。
     */
    public record StocktakeRow(String id, String stocktakeNo, String warehouseId, String warehouseName,
                        String name, String status, LocalDate plannedDate, Timestamp completedAt,
                        Timestamp adjustedAt, String operator, String remark, Timestamp createdAt,
                        Timestamp updatedAt) {
    }

    /**
     * StocktakeLineRow 行模型。
     */
    public record StocktakeLineRow(String id, String stocktakeId, String materialId, String materialCode,
                            String materialName, String unit, String locationId,
                            String locationName, String batchNo, BigDecimal bookQuantity,
                            BigDecimal countedQuantity, BigDecimal differenceQuantity,
                            BigDecimal unitCost, BigDecimal differenceAmount, boolean adjusted,
                            String remark) {
    }

    /**
     * AlertRow 行模型。
     */
    public record AlertRow(String id, String materialId, String materialCode, String materialName,
                    String warehouseId, String warehouseName, String unit, BigDecimal quantity,
                    BigDecimal safetyStock, String status, String eventId, Timestamp detectedAt,
                    Timestamp resolvedAt) {
    }

    public static final RowMapper<SupplierCategoryRow> CATEGORY_MAPPER = (rs, i) -> new SupplierCategoryRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"), rs.getString("status"),
            rs.getInt("sort_order"), rs.getInt("supplier_count"));

    public static final RowMapper<SupplierRow> SUPPLIER_MAPPER = (rs, i) -> new SupplierRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("category_id"), rs.getString("category_code"),
            rs.getString("category_name"), rs.getString("level"), rs.getString("status"),
            rs.getString("tax_no"), rs.getString("contact_name"), rs.getString("contact_phone"),
            rs.getString("contact_email"), rs.getString("address"), rs.getString("bank_name"),
            rs.getString("bank_account"), rs.getString("payment_terms"), rs.getString("currency"),
            rs.getString("remark"), rs.getString("created_by"), rs.getString("submitted_by"),
            rs.getTimestamp("submitted_at"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("reject_reason"),
            rs.getString("freeze_reason"), rs.getString("blacklist_reason"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<QualificationRow> QUALIFICATION_MAPPER = (rs, i) -> new QualificationRow(
            rs.getString("id"), rs.getString("supplier_id"), rs.getString("type"),
            rs.getString("name"), rs.getString("file_ref"), rs.getString("file_name"),
            localDate(rs.getDate("issued_at")), localDate(rs.getDate("expires_at")),
            rs.getString("status"), rs.getString("remark"), rs.getTimestamp("created_at"));

    public static final RowMapper<EvaluationRow> EVALUATION_MAPPER = (rs, i) -> new EvaluationRow(
            rs.getString("id"), rs.getString("supplier_id"), rs.getString("period_no"),
            rs.getBigDecimal("delivery_score"), rs.getBigDecimal("quality_score"),
            rs.getBigDecimal("price_score"), rs.getBigDecimal("service_score"),
            rs.getBigDecimal("total_score"), rs.getString("grade"), rs.getString("evaluator"),
            rs.getTimestamp("evaluated_at"), rs.getString("remark"));

    public static final RowMapper<RequisitionRow> REQUISITION_MAPPER = (rs, i) -> new RequisitionRow(
            rs.getString("id"), rs.getString("requisition_no"), rs.getString("title"),
            rs.getString("department_id"), rs.getString("department_name"), rs.getString("applicant"),
            localDate(rs.getDate("required_date")), rs.getString("status"), rs.getString("currency"),
            rs.getBigDecimal("total_amount"), rs.getString("remark"), rs.getString("submitted_by"),
            rs.getTimestamp("submitted_at"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("reject_reason"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<RequisitionLineRow> REQUISITION_LINE_MAPPER =
            (rs, i) -> new RequisitionLineRow(rs.getString("id"), rs.getString("requisition_id"),
                    rs.getInt("line_no"), rs.getString("material_id"), rs.getString("material_code"),
                    rs.getString("material_name"), rs.getString("spec"), rs.getString("unit"),
                    rs.getBigDecimal("quantity"), rs.getBigDecimal("estimated_unit_price"),
                    rs.getBigDecimal("amount"), rs.getString("remark"));

    public static final RowMapper<RfqRow> RFQ_MAPPER = (rs, i) -> new RfqRow(
            rs.getString("id"), rs.getString("rfq_no"), rs.getString("requisition_id"),
            rs.getString("title"), rs.getString("status"), localDate(rs.getDate("deadline")),
            rs.getString("buyer"), rs.getString("awarded_supplier_id"),
            rs.getString("awarded_supplier_name"), rs.getString("awarded_quote_id"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<QuoteRow> QUOTE_MAPPER = (rs, i) -> new QuoteRow(
            rs.getString("id"), rs.getString("rfq_id"), rs.getString("supplier_id"),
            rs.getString("supplier_name"), rs.getString("quote_no"), rs.getInt("lead_days"),
            localDate(rs.getDate("valid_until")), rs.getBigDecimal("total_amount"),
            rs.getBoolean("selected"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<QuoteLineRow> QUOTE_LINE_MAPPER = (rs, i) -> new QuoteLineRow(
            rs.getString("id"), rs.getString("quote_id"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
            rs.getBigDecimal("amount"));

    public static final RowMapper<OrderRow> ORDER_MAPPER = (rs, i) -> new OrderRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("requisition_id"),
            rs.getString("rfq_id"), rs.getString("supplier_id"), rs.getString("supplier_code"),
            rs.getString("supplier_name"), rs.getString("contract_id"),
            localDate(rs.getDate("order_date")), localDate(rs.getDate("expected_date")),
            rs.getString("status"), rs.getString("currency"), rs.getBigDecimal("amount_net"),
            rs.getBigDecimal("tax_amount"), rs.getBigDecimal("total_amount"),
            rs.getString("payment_terms"), rs.getString("remark"), rs.getString("submitted_by"),
            rs.getTimestamp("submitted_at"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("cancel_reason"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<OrderLineRow> ORDER_LINE_MAPPER = (rs, i) -> new OrderLineRow(
            rs.getString("id"), rs.getString("order_id"), rs.getInt("line_no"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("spec"), rs.getString("unit"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("received_quantity"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"));

    public static final RowMapper<ReceiptRow> RECEIPT_MAPPER = (rs, i) -> new ReceiptRow(
            rs.getString("id"), rs.getString("receipt_no"), rs.getString("type"),
            rs.getString("status"), rs.getString("order_id"), rs.getString("order_no"),
            rs.getString("supplier_id"), rs.getString("supplier_name"),
            rs.getString("warehouse_id"), localDate(rs.getDate("receipt_date")),
            rs.getBigDecimal("total_amount"), rs.getString("operator"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("confirmed_at"));

    public static final RowMapper<ReceiptLineRow> RECEIPT_LINE_MAPPER = (rs, i) -> new ReceiptLineRow(
            rs.getString("id"), rs.getString("receipt_id"), rs.getString("order_line_id"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getBigDecimal("quantity"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"), rs.getString("batch_no"),
            rs.getString("location_id"), rs.getString("remark"));

    public static final RowMapper<PriceRow> PRICE_MAPPER = (rs, i) -> new PriceRow(
            rs.getString("id"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("supplier_id"), rs.getString("supplier_name"),
            rs.getBigDecimal("price"), rs.getString("currency"),
            localDate(rs.getDate("effective_from")), localDate(rs.getDate("effective_to")),
            rs.getString("source"), rs.getString("source_ref"), rs.getTimestamp("created_at"));

    public static final RowMapper<WarehouseRow> WAREHOUSE_MAPPER = (rs, i) -> new WarehouseRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("address"), rs.getString("manager"), rs.getString("status"),
            rs.getInt("location_count"), rs.getBigDecimal("stock_value"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<LocationRow> LOCATION_MAPPER = (rs, i) -> new LocationRow(
            rs.getString("id"), rs.getString("warehouse_id"), rs.getString("code"),
            rs.getString("name"), rs.getString("status"), rs.getTimestamp("created_at"));

    public static final RowMapper<MaterialRow> MATERIAL_MAPPER = (rs, i) -> new MaterialRow(
            rs.getString("id"), rs.getString("sku"), rs.getString("name"), rs.getString("spec"),
            rs.getString("unit"), rs.getString("category"), rs.getBoolean("batch_managed"),
            rs.getBigDecimal("safety_stock"), rs.getString("status"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("available_quantity"),
            rs.getBigDecimal("avg_cost"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<StockRow> STOCK_MAPPER = (rs, i) -> new StockRow(
            rs.getString("id"), rs.getString("warehouse_id"), rs.getString("warehouse_name"),
            rs.getString("location_id"), rs.getString("location_name"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getString("batch_no"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("reserved_quantity"),
            rs.getBigDecimal("avg_cost"), rs.getTimestamp("updated_at"));

    public static final RowMapper<MovementRow> MOVEMENT_MAPPER = (rs, i) -> new MovementRow(
            rs.getString("id"), rs.getString("movement_type"), rs.getString("warehouse_id"),
            rs.getString("warehouse_name"), rs.getString("location_id"),
            rs.getString("location_name"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
            rs.getString("batch_no"), rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_cost"),
            rs.getBigDecimal("amount"), rs.getBigDecimal("balance_after"),
            rs.getString("source_type"), rs.getString("source_ref"), rs.getString("operator"),
            rs.getTimestamp("occurred_at"), rs.getString("remark"));

    public static final RowMapper<ReservationRow> RESERVATION_MAPPER = (rs, i) -> new ReservationRow(
            rs.getString("id"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("warehouse_id"),
            rs.getBigDecimal("quantity"), rs.getBigDecimal("consumed_quantity"),
            rs.getString("status"), rs.getString("source_type"), rs.getString("source_ref"),
            rs.getString("remark"), rs.getTimestamp("expires_at"), rs.getTimestamp("created_at"));

    public static final RowMapper<StocktakeRow> STOCKTAKE_MAPPER = (rs, i) -> new StocktakeRow(
            rs.getString("id"), rs.getString("stocktake_no"), rs.getString("warehouse_id"),
            rs.getString("warehouse_name"), rs.getString("name"), rs.getString("status"),
            localDate(rs.getDate("planned_date")), rs.getTimestamp("completed_at"),
            rs.getTimestamp("adjusted_at"), rs.getString("operator"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<StocktakeLineRow> STOCKTAKE_LINE_MAPPER =
            (rs, i) -> new StocktakeLineRow(rs.getString("id"), rs.getString("stocktake_id"),
                    rs.getString("material_id"), rs.getString("material_code"),
                    rs.getString("material_name"), rs.getString("unit"),
                    rs.getString("location_id"), rs.getString("location_name"),
                    rs.getString("batch_no"), rs.getBigDecimal("book_quantity"),
                    rs.getBigDecimal("counted_quantity"),
                    rs.getBigDecimal("difference_quantity"), rs.getBigDecimal("unit_cost"),
                    rs.getBigDecimal("difference_amount"), rs.getBoolean("adjusted"),
                    rs.getString("remark"));

    public static final RowMapper<AlertRow> ALERT_MAPPER = (rs, i) -> new AlertRow(
            rs.getString("id"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("warehouse_id"),
            rs.getString("warehouse_name"), rs.getString("unit"), rs.getBigDecimal("quantity"),
            rs.getBigDecimal("safety_stock"), rs.getString("status"), rs.getString("event_id"),
            rs.getTimestamp("detected_at"), rs.getTimestamp("resolved_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
