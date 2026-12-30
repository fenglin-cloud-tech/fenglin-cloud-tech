package com.fenglin.cloud.scm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 供应链接口数据传输对象：字段与 ecosystem/contracts/openapi/scm.yaml 一一对应。
 * 金额与数量统一使用 BigDecimal，JSON 序列化为数字。
 */
public final class ScmDtos {

    private ScmDtos() {
    }

    /** 通用动作请求：审批意见 / 冻结、拉黑、取消原因。 */
    public record ScmActionRequest(String comment, String reason) {
    }

    // ---------------------------------------------------------------- 供应商管理

    /**
     * 供应商记录，作为供应链域内部传递的数据载体。
     */
    public record SupplierCategory(String id, String code, String name, String status,
                                   int sortOrder, int supplierCount) {
    }

    /**
     * 供应商请求体，字段与契约 schema 一一对应。
     */
    public record SupplierCategoryRequest(@NotBlank String code, @NotBlank String name, String status,
                                          Integer sortOrder) {
    }

    /**
     * 供应商记录，作为供应链域内部传递的数据载体。
     */
    public record Supplier(String id, String code, String name, String categoryId,
                           String categoryCode, String categoryName, String level, String levelLabel,
                           String status, String statusLabel, String taxNo, String contactName,
                           String contactPhone, String contactEmail, String address,
                           String bankName, String bankAccount, String paymentTerms, String currency,
                           String remark, String createdBy, String submittedBy, String submittedAt,
                           String approvedBy, String approvedAt, String rejectReason,
                           String freezeReason, String blacklistReason, BigDecimal latestScore,
                           String latestGrade, String latestGradeLabel, String createdAt,
                           String updatedAt) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Qualification(String id, String type, String name, String fileRef, String fileName,
                                String issuedAt, String expiresAt, String status, String remark,
                                String createdAt) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record QualificationRequest(String type, @NotBlank String name, @NotBlank String fileRef, String fileName,
                                       String issuedAt, String expiresAt, String status,
                                       String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Evaluation(String id, String supplierId, String periodNo,
                             BigDecimal deliveryScore, BigDecimal qualityScore,
                             BigDecimal priceScore, BigDecimal serviceScore, BigDecimal totalScore,
                             String grade, String gradeLabel, String evaluator, String evaluatedAt,
                             String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record EvaluationRequest(@NotBlank String periodNo, BigDecimal deliveryScore,
                                    BigDecimal qualityScore, BigDecimal priceScore,
                                    BigDecimal serviceScore, String remark) {
    }

    /**
     * 供应商明细记录，作为供应链域内部传递的数据载体。
     */
    public record SupplierDetail(Supplier supplier, List<Qualification> qualifications,
                                 List<Evaluation> evaluations) {
    }

    /**
     * 供应商分页记录，作为供应链域内部传递的数据载体。
     */
    public record SupplierPage(List<Supplier> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    /**
     * 供应商请求体，字段与契约 schema 一一对应。
     */
    public record SupplierRequest(String code, @NotBlank String name, String categoryId, String level,
                                  String taxNo, String contactName, String contactPhone,
                                  String contactEmail, String address, String bankName,
                                  String bankAccount, String paymentTerms, String remark) {
    }

    // ---------------------------------------------------------------- 采购管理

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record RequisitionLineInput(String materialId, String materialCode, String materialName,
                                       String spec, String unit, BigDecimal quantity,
                                       BigDecimal estimatedUnitPrice, String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record RequisitionRequest(@NotBlank String title, @NotBlank String departmentId, String departmentName,
                                     String applicant, String requiredDate, String currency,
                                     String remark, List<RequisitionLineInput> lines) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record RequisitionLine(String id, int lineNo, String materialId, String materialCode,
                                  String materialName, String spec, String unit,
                                  BigDecimal quantity, BigDecimal estimatedUnitPrice,
                                  BigDecimal amount, String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Requisition(String id, String requisitionNo, String title, String departmentId,
                              String departmentName, String applicant, String requiredDate,
                              String status, String statusLabel, String currency,
                              BigDecimal totalAmount, String remark, String submittedBy,
                              String submittedAt, String approvedBy, String approvedAt,
                              String rejectReason, List<RequisitionLine> lines, String createdAt,
                              String updatedAt) {
    }

    /**
     * 分页记录，作为供应链域内部传递的数据载体。
     */
    public record RequisitionPage(List<Requisition> items, int total, int page, int size,
                                  Map<String, Integer> statusCounts) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record RfqRequest(@NotBlank String requisitionId, String title, String deadline, String buyer,
                             String remark) {
    }

    /**
     * 报价记录，作为供应链域内部传递的数据载体。
     */
    public record QuoteLineInput(String materialId, String materialCode, String materialName,
                                 String unit, BigDecimal quantity, BigDecimal unitPrice) {
    }

    /**
     * 报价请求体，字段与契约 schema 一一对应。
     */
    public record QuoteRequest(@NotBlank String supplierId, String quoteNo, Integer leadDays,
                               String validUntil, String remark, List<QuoteLineInput> lines) {
    }

    /**
     * 报价记录，作为供应链域内部传递的数据载体。
     */
    public record QuoteLine(String id, String materialId, String materialCode, String materialName,
                            String unit, BigDecimal quantity, BigDecimal unitPrice,
                            BigDecimal amount) {
    }

    /**
     * 报价记录，作为供应链域内部传递的数据载体。
     */
    public record Quote(String id, String rfqId, String supplierId, String supplierName,
                        String quoteNo, int leadDays, String validUntil, BigDecimal totalAmount,
                        boolean selected, String status, String remark, List<QuoteLine> lines,
                        String createdAt) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Rfq(String id, String rfqNo, String requisitionId, String requisitionNo,
                      String title, String status, String statusLabel, String deadline,
                      String buyer, String awardedSupplierId, String awardedSupplierName,
                      String awardedQuoteId, String remark, int quoteCount, String createdAt,
                      String updatedAt) {
    }

    /**
     * 明细记录，作为供应链域内部传递的数据载体。
     */
    public record RfqDetail(Rfq rfq, List<Quote> quotes) {
    }

    /**
     * 分页记录，作为供应链域内部传递的数据载体。
     */
    public record RfqPage(List<Rfq> items, int total, int page, int size,
                          Map<String, Integer> statusCounts) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record AwardRequest(String quoteId, String remark) {
    }

    /**
     * 订单记录，作为供应链域内部传递的数据载体。
     */
    public record OrderLineInput(String materialId, String materialCode, String materialName,
                                 String spec, String unit, BigDecimal quantity,
                                 BigDecimal unitPrice) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record PurchaseOrderRequest(@NotBlank String supplierId, String contractId, String orderDate,
                                       String expectedDate, String currency, String paymentTerms,
                                       String remark, List<OrderLineInput> lines) {
    }

    /**
     * 订单记录，作为供应链域内部传递的数据载体。
     */
    public record PurchaseOrderLine(String id, int lineNo, String materialId, String materialCode,
                                    String materialName, String spec, String unit,
                                    BigDecimal quantity, BigDecimal receivedQuantity,
                                    BigDecimal unitPrice, BigDecimal amount) {
    }

    /**
     * 订单记录，作为供应链域内部传递的数据载体。
     */
    public record PurchaseOrder(String id, String orderNo, String requisitionId, String rfqId,
                                String supplierId, String supplierCode, String supplierName,
                                String contractId, String orderDate, String expectedDate,
                                String status, String statusLabel, String currency,
                                BigDecimal amountNet, BigDecimal taxAmount, BigDecimal totalAmount,
                                String paymentTerms, String remark, String submittedBy,
                                String submittedAt, String approvedBy, String approvedAt,
                                String cancelReason, List<PurchaseOrderLine> lines, String createdAt,
                                String updatedAt) {
    }

    /**
     * 订单分页记录，作为供应链域内部传递的数据载体。
     */
    public record PurchaseOrderPage(List<PurchaseOrder> items, int total, int page, int size,
                                    Map<String, Integer> statusCounts) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record ReceiptLineInput(String orderLineId, BigDecimal quantity, String batchNo,
                                   String locationId, String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record ReceiptRequest(String type, @NotBlank String warehouseId, String receiptDate,
                                 String remark, List<ReceiptLineInput> lines) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record ReceiptLine(String id, String orderLineId, String materialId,
                              String materialCode, String materialName, String unit,
                              BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount,
                              String batchNo, String locationId, String locationName,
                              String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record GoodsReceipt(String id, String receiptNo, String type, String typeLabel,
                               String status, String orderId, String orderNo, String supplierId,
                               String supplierName, String warehouseId, String warehouseName,
                               String receiptDate, BigDecimal totalAmount, String operator,
                               String remark, List<ReceiptLine> lines, String createdAt,
                               String confirmedAt) {
    }

    /**
     * 分页记录，作为供应链域内部传递的数据载体。
     */
    public record ReceiptPage(List<GoodsReceipt> items, int total, int page, int size) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record PriceRecord(String id, String materialId, String materialCode,
                              String materialName, String supplierId, String supplierName,
                              BigDecimal price, String currency, String effectiveFrom,
                              String effectiveTo, String source, String sourceRef,
                              String createdAt) {
    }

    // ---------------------------------------------------------------- 库存与仓储

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Warehouse(String id, String code, String name, String address, String manager,
                            String status, int locationCount, BigDecimal stockValue,
                            String createdAt, String updatedAt) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record WarehouseRequest(@NotBlank String code, @NotBlank String name, String address, String manager,
                                   String status) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Location(String id, String warehouseId, String code, String name, String status,
                           String createdAt) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record LocationRequest(@NotBlank String code, @NotBlank String name, String status) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Material(String id, String sku, String name, String spec, String unit,
                           String category, boolean batchManaged, BigDecimal safetyStock,
                           String status, BigDecimal quantity, BigDecimal availableQuantity,
                           BigDecimal avgCost, boolean lowStock, String createdAt,
                           String updatedAt) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record MaterialRequest(@NotBlank String sku, @NotBlank String name, String spec, @NotBlank String unit,
                                  String category, Boolean batchManaged, BigDecimal safetyStock, String status) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Stock(String id, String warehouseId, String warehouseName, String locationId,
                        String locationName, String materialId, String materialCode,
                        String materialName, String unit, String batchNo, BigDecimal quantity,
                        BigDecimal reservedQuantity, BigDecimal availableQuantity,
                        BigDecimal avgCost, BigDecimal stockValue, String updatedAt) {
    }

    /** 库存余额分页结果：pages 为总页数，便于前端直接渲染分页器。 */
    public record StockPage(List<Stock> items, int total, int page, int size, int pages) {
    }

    /** 服务间只读库存快照：制造域 MRP 净需求计算使用，不含成本与库位明细。 */
    public record StockSnapshot(String materialId, String materialCode, String materialName,
                                String unit, String warehouseId, BigDecimal quantity,
                                BigDecimal reservedQuantity) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record IssueRequest(String materialId, @NotBlank String warehouseId, String locationId,
                               String batchNo, BigDecimal quantity, String sourceType,
                               String sourceRef, String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record TransferRequest(String materialId, @NotBlank String fromWarehouseId, String fromLocationId,
                                  String batchNo, @NotBlank String toWarehouseId, String toLocationId,
                                  BigDecimal quantity, String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record ReserveRequest(String materialId, @NotBlank String warehouseId, BigDecimal quantity,
                                 String sourceType, String sourceRef, String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Reservation(String id, String materialId, String materialCode,
                              String materialName, String warehouseId, BigDecimal quantity,
                              String status, String sourceType, String sourceRef, String remark,
                              String createdAt) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record StockMovement(String id, String movementType, String movementTypeLabel,
                                String warehouseId, String warehouseName, String locationId,
                                String locationName, String materialId, String materialCode,
                                String materialName, String unit, String batchNo,
                                BigDecimal quantity, BigDecimal unitCost, BigDecimal amount,
                                BigDecimal balanceAfter, String sourceType, String sourceRef,
                                String operator, String occurredAt, String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record StocktakeRequest(@NotBlank String warehouseId, String name, String plannedDate,
                                   String remark) {
    }

    /**
     * 供应链请求体，字段与契约 schema 一一对应。
     */
    public record CountRequest(String countedQuantity, String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record StocktakeLine(String id, String materialId, String materialCode,
                                String materialName, String unit, String locationId,
                                String locationName, String batchNo, BigDecimal bookQuantity,
                                BigDecimal countedQuantity, BigDecimal differenceQuantity,
                                BigDecimal unitCost, BigDecimal differenceAmount, boolean adjusted,
                                String remark) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record Stocktake(String id, String stocktakeNo, String warehouseId, String warehouseName,
                            String name, String status, String statusLabel, String plannedDate,
                            String completedAt, String adjustedAt, String operator, String remark,
                            List<StocktakeLine> lines, String createdAt, String updatedAt) {
    }

    /**
     * 分页记录，作为供应链域内部传递的数据载体。
     */
    public record StocktakePage(List<Stocktake> items, int total, int page, int size,
                                Map<String, Integer> statusCounts) {
    }

    /**
     * 供应链记录，作为供应链域内部传递的数据载体。
     */
    public record StockAlert(String id, String materialId, String materialCode,
                             String materialName, String warehouseId, String warehouseName,
                             String unit, BigDecimal quantity, BigDecimal safetyStock,
                             String status, String detectedAt, String resolvedAt) {
    }
}
