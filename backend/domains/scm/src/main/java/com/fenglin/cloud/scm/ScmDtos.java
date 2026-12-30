package com.fenglin.cloud.scm;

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

    public record SupplierCategory(String id, String code, String name, String status,
                                   int sortOrder, int supplierCount) {
    }

    public record SupplierCategoryRequest(@NotBlank String code, @NotBlank String name, String status,
                                          Integer sortOrder) {
    }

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

    public record Qualification(String id, String type, String name, String fileRef, String fileName,
                                String issuedAt, String expiresAt, String status, String remark,
                                String createdAt) {
    }

    public record QualificationRequest(String type, @NotBlank String name, @NotBlank String fileRef, String fileName,
                                       String issuedAt, String expiresAt, String status,
                                       String remark) {
    }

    public record Evaluation(String id, String supplierId, String periodNo,
                             BigDecimal deliveryScore, BigDecimal qualityScore,
                             BigDecimal priceScore, BigDecimal serviceScore, BigDecimal totalScore,
                             String grade, String gradeLabel, String evaluator, String evaluatedAt,
                             String remark) {
    }

    public record EvaluationRequest(@NotBlank String periodNo, BigDecimal deliveryScore,
                                    BigDecimal qualityScore, BigDecimal priceScore,
                                    BigDecimal serviceScore, String remark) {
    }

    public record SupplierDetail(Supplier supplier, List<Qualification> qualifications,
                                 List<Evaluation> evaluations) {
    }

    public record SupplierPage(List<Supplier> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    public record SupplierRequest(String code, @NotBlank String name, String categoryId, String level,
                                  String taxNo, String contactName, String contactPhone,
                                  String contactEmail, String address, String bankName,
                                  String bankAccount, String paymentTerms, String remark) {
    }

    // ---------------------------------------------------------------- 采购管理

    public record RequisitionLineInput(String materialId, String materialCode, String materialName,
                                       String spec, String unit, BigDecimal quantity,
                                       BigDecimal estimatedUnitPrice, String remark) {
    }

    public record RequisitionRequest(@NotBlank String title, @NotBlank String departmentId, String departmentName,
                                     String applicant, String requiredDate, String currency,
                                     String remark, List<RequisitionLineInput> lines) {
    }

    public record RequisitionLine(String id, int lineNo, String materialId, String materialCode,
                                  String materialName, String spec, String unit,
                                  BigDecimal quantity, BigDecimal estimatedUnitPrice,
                                  BigDecimal amount, String remark) {
    }

    public record Requisition(String id, String requisitionNo, String title, String departmentId,
                              String departmentName, String applicant, String requiredDate,
                              String status, String statusLabel, String currency,
                              BigDecimal totalAmount, String remark, String submittedBy,
                              String submittedAt, String approvedBy, String approvedAt,
                              String rejectReason, List<RequisitionLine> lines, String createdAt,
                              String updatedAt) {
    }

    public record RequisitionPage(List<Requisition> items, int total, int page, int size,
                                  Map<String, Integer> statusCounts) {
    }

    public record RfqRequest(@NotBlank String requisitionId, String title, String deadline, String buyer,
                             String remark) {
    }

    public record QuoteLineInput(String materialId, String materialCode, String materialName,
                                 String unit, BigDecimal quantity, BigDecimal unitPrice) {
    }

    public record QuoteRequest(@NotBlank String supplierId, String quoteNo, Integer leadDays,
                               String validUntil, String remark, List<QuoteLineInput> lines) {
    }

    public record QuoteLine(String id, String materialId, String materialCode, String materialName,
                            String unit, BigDecimal quantity, BigDecimal unitPrice,
                            BigDecimal amount) {
    }

    public record Quote(String id, String rfqId, String supplierId, String supplierName,
                        String quoteNo, int leadDays, String validUntil, BigDecimal totalAmount,
                        boolean selected, String status, String remark, List<QuoteLine> lines,
                        String createdAt) {
    }

    public record Rfq(String id, String rfqNo, String requisitionId, String requisitionNo,
                      String title, String status, String statusLabel, String deadline,
                      String buyer, String awardedSupplierId, String awardedSupplierName,
                      String awardedQuoteId, String remark, int quoteCount, String createdAt,
                      String updatedAt) {
    }

    public record RfqDetail(Rfq rfq, List<Quote> quotes) {
    }

    public record RfqPage(List<Rfq> items, int total, int page, int size,
                          Map<String, Integer> statusCounts) {
    }

    public record AwardRequest(String quoteId, String remark) {
    }

    public record OrderLineInput(String materialId, String materialCode, String materialName,
                                 String spec, String unit, BigDecimal quantity,
                                 BigDecimal unitPrice) {
    }

    public record PurchaseOrderRequest(@NotBlank String supplierId, String contractId, String orderDate,
                                       String expectedDate, String currency, String paymentTerms,
                                       String remark, List<OrderLineInput> lines) {
    }

    public record PurchaseOrderLine(String id, int lineNo, String materialId, String materialCode,
                                    String materialName, String spec, String unit,
                                    BigDecimal quantity, BigDecimal receivedQuantity,
                                    BigDecimal unitPrice, BigDecimal amount) {
    }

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

    public record PurchaseOrderPage(List<PurchaseOrder> items, int total, int page, int size,
                                    Map<String, Integer> statusCounts) {
    }

    public record ReceiptLineInput(String orderLineId, BigDecimal quantity, String batchNo,
                                   String locationId, String remark) {
    }

    public record ReceiptRequest(String type, @NotBlank String warehouseId, String receiptDate,
                                 String remark, List<ReceiptLineInput> lines) {
    }

    public record ReceiptLine(String id, String orderLineId, String materialId,
                              String materialCode, String materialName, String unit,
                              BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount,
                              String batchNo, String locationId, String locationName,
                              String remark) {
    }

    public record GoodsReceipt(String id, String receiptNo, String type, String typeLabel,
                               String status, String orderId, String orderNo, String supplierId,
                               String supplierName, String warehouseId, String warehouseName,
                               String receiptDate, BigDecimal totalAmount, String operator,
                               String remark, List<ReceiptLine> lines, String createdAt,
                               String confirmedAt) {
    }

    public record ReceiptPage(List<GoodsReceipt> items, int total, int page, int size) {
    }

    public record PriceRecord(String id, String materialId, String materialCode,
                              String materialName, String supplierId, String supplierName,
                              BigDecimal price, String currency, String effectiveFrom,
                              String effectiveTo, String source, String sourceRef,
                              String createdAt) {
    }

    // ---------------------------------------------------------------- 库存与仓储

    public record Warehouse(String id, String code, String name, String address, String manager,
                            String status, int locationCount, BigDecimal stockValue,
                            String createdAt, String updatedAt) {
    }

    public record WarehouseRequest(@NotBlank String code, @NotBlank String name, String address, String manager,
                                   String status) {
    }

    public record Location(String id, String warehouseId, String code, String name, String status,
                           String createdAt) {
    }

    public record LocationRequest(@NotBlank String code, @NotBlank String name, String status) {
    }

    public record Material(String id, String sku, String name, String spec, String unit,
                           String category, boolean batchManaged, BigDecimal safetyStock,
                           String status, BigDecimal quantity, BigDecimal availableQuantity,
                           BigDecimal avgCost, boolean lowStock, String createdAt,
                           String updatedAt) {
    }

    public record MaterialRequest(@NotBlank String sku, @NotBlank String name, String spec, @NotBlank String unit,
                                  String category, Boolean batchManaged, BigDecimal safetyStock, String status) {
    }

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

    public record IssueRequest(String materialId, @NotBlank String warehouseId, String locationId,
                               String batchNo, BigDecimal quantity, String sourceType,
                               String sourceRef, String remark) {
    }

    public record TransferRequest(String materialId, @NotBlank String fromWarehouseId, String fromLocationId,
                                  String batchNo, @NotBlank String toWarehouseId, String toLocationId,
                                  BigDecimal quantity, String remark) {
    }

    public record ReserveRequest(String materialId, @NotBlank String warehouseId, BigDecimal quantity,
                                 String sourceType, String sourceRef, String remark) {
    }

    public record Reservation(String id, String materialId, String materialCode,
                              String materialName, String warehouseId, BigDecimal quantity,
                              String status, String sourceType, String sourceRef, String remark,
                              String createdAt) {
    }

    public record StockMovement(String id, String movementType, String movementTypeLabel,
                                String warehouseId, String warehouseName, String locationId,
                                String locationName, String materialId, String materialCode,
                                String materialName, String unit, String batchNo,
                                BigDecimal quantity, BigDecimal unitCost, BigDecimal amount,
                                BigDecimal balanceAfter, String sourceType, String sourceRef,
                                String operator, String occurredAt, String remark) {
    }

    public record StocktakeRequest(@NotBlank String warehouseId, String name, String plannedDate,
                                   String remark) {
    }

    public record CountRequest(String countedQuantity, String remark) {
    }

    public record StocktakeLine(String id, String materialId, String materialCode,
                                String materialName, String unit, String locationId,
                                String locationName, String batchNo, BigDecimal bookQuantity,
                                BigDecimal countedQuantity, BigDecimal differenceQuantity,
                                BigDecimal unitCost, BigDecimal differenceAmount, boolean adjusted,
                                String remark) {
    }

    public record Stocktake(String id, String stocktakeNo, String warehouseId, String warehouseName,
                            String name, String status, String statusLabel, String plannedDate,
                            String completedAt, String adjustedAt, String operator, String remark,
                            List<StocktakeLine> lines, String createdAt, String updatedAt) {
    }

    public record StocktakePage(List<Stocktake> items, int total, int page, int size,
                                Map<String, Integer> statusCounts) {
    }

    public record StockAlert(String id, String materialId, String materialCode,
                             String materialName, String warehouseId, String warehouseName,
                             String unit, BigDecimal quantity, BigDecimal safetyStock,
                             String status, String detectedAt, String resolvedAt) {
    }
}
