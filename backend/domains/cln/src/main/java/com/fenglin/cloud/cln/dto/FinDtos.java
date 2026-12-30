package com.fenglin.cloud.cln.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 医疗收费与医保结算请求/响应模型（FIN-V01a / FIN-V01b 医疗扩展）。
 * 金额统一 BigDecimal，JSON 序列化为数值；与 contracts/healthcare.openapi.yaml 对齐。
 */
public final class FinDtos {

    private FinDtos() {
    }

    // ---------------------------------------------------------------- 收费项目与价表

    /**
     * 项目请求体，字段与契约 schema 一一对应。
     */
    public record MedicalItemRequest(@NotBlank String itemCode, @NotBlank String itemName, String category, String spec,
                                     String unit, BigDecimal currentPrice,
                                     String insuranceCategory, BigDecimal taxRate, String status,
                                     Integer version) {
    }

    /**
     * 项目视图对象，仅承载对外展示字段。
     */
    public record MedicalItemView(String itemId, String itemCode, String itemName, String category,
                                  String spec, String unit, BigDecimal currentPrice,
                                  String insuranceCategory, BigDecimal taxRate, String status,
                                  int version) {
    }

    /**
     * 项目分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record MedicalItemPage(List<MedicalItemView> items, int total, int page, int size,
                                  int pages) {
    }

    /**
     * 项目请求体，字段与契约 schema 一一对应。
     */
    public record MedicalItemPriceRequest(BigDecimal price, String effectiveFrom) {
    }

    /**
     * 项目视图对象，仅承载对外展示字段。
     */
    public record MedicalItemPriceView(String priceId, String itemId, BigDecimal price,
                                       String effectiveFrom, String effectiveTo, int version) {
    }

    // ---------------------------------------------------------------- 收费单、试算与收款

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record ChargeLineRequest(String itemId, BigDecimal quantity) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record ChargeCreateRequest(String visitId, String registrationId, @NotBlank String patientId,
                                      String source, String campusId,
                                      List<ChargeLineRequest> lines) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record DraftLinesRequest(String visitId, List<String> orderIds, String campusId) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record ChargeLineView(String lineId, String sourceOrderId, String itemId, String itemCode,
                                 String itemName, BigDecimal quantity, BigDecimal unitPrice,
                                 BigDecimal amount, String insuranceCategory,
                                 BigDecimal selfPayRatio, String status) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record ChargeView(String chargeId, String chargeNo, String visitId, String registrationId,
                             String patientId, String campusId, String source,
                             BigDecimal totalAmount, BigDecimal discountAmount,
                             BigDecimal insuranceAmount, BigDecimal selfPayAmount,
                             BigDecimal paidAmount, BigDecimal refundedAmount, String status,
                             String paymentMethod, String invoiceStatus, String invoiceNo,
                             String paidAt, int version, List<ChargeLineView> lines) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record ChargePage(List<ChargeView> items, int total, int page, int size, int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record ChargePreviewRequest(String regionCode, String policyVersion) {
    }

    /**
     * 临床医疗记录，作为临床医疗域内部传递的数据载体。
     */
    public record ChargePreview(String chargeId, BigDecimal totalAmount, BigDecimal insuranceAmount,
                                BigDecimal selfPayAmount, BigDecimal personalAccountAmount,
                                BigDecimal roundingAdjustment, List<ChargeLineView> lines) {
    }

    /**
     * 支付记录，作为临床医疗域内部传递的数据载体。
     */
    public record PaymentLine(String method, BigDecimal amount, String transactionNo) {
    }

    /**
     * 薪酬请求体，字段与契约 schema 一一对应。
     */
    public record ChargePayRequest(List<PaymentLine> payments, Boolean invoiceRequested,
                                   String remark) {
    }

    /**
     * 发票记录，作为临床医疗域内部传递的数据载体。
     */
    public record InvoiceReference(String status, String invoiceNo) {
    }

    /**
     * 薪酬记录，作为临床医疗域内部传递的数据载体。
     */
    public record ChargePayResult(String chargeId, String chargeNo, String status,
                                  BigDecimal totalAmount, BigDecimal paidAmount,
                                  BigDecimal insuranceAmount, BigDecimal selfPayAmount,
                                  InvoiceReference invoice, String paidAt) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record ChargeCancelRequest(String reason) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record RefundCreateRequest(BigDecimal amount, List<String> lines, @NotBlank String reason,
                                      String refundMethod) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record RefundView(String refundId, String refundNo, String chargeId, String visitId,
                             String patientId, BigDecimal amount, String reason, String status,
                             String requestedBy, String approvedBy, String refundedAt,
                             String createdAt) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record RefundPage(List<RefundView> items, int total, int page, int size, int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record RefundApproveRequest(Boolean approved, String comment) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record InvoiceRequest(String invoiceType, String buyerTitle) {
    }

    /**
     * 发票记录，作为临床医疗域内部传递的数据载体。
     */
    public record InvoiceResult(String chargeId, String invoiceStatus, String invoiceNo) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record DayCloseRequest(String closeDate, String cashierId, BigDecimal differenceAmount,
                                  String differenceReason) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record DayCloseView(String dayCloseId, String closeNo, String campusId, String cashierId,
                               String closeDate, int chargeCount, BigDecimal totalAmount,
                               BigDecimal cashAmount, BigDecimal electronicAmount,
                               BigDecimal refundAmount, BigDecimal differenceAmount,
                               String differenceReason, String status, String confirmedAt) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record DayClosePage(List<DayCloseView> items, int total, int page, int size, int pages) {
    }

    // ---------------------------------------------------------------- 医保目录与结算

    /**
     * 目录请求体，字段与契约 schema 一一对应。
     */
    public record InsuranceCatalogRequest(@NotBlank String regionCode, @NotBlank String policyVersion,
                                          String catalogType, @NotBlank String insuranceCode, String itemCode,
                                          String reimburseGrade, BigDecimal selfPayRatio,
                                          BigDecimal limitAmount, String effectiveFrom,
                                          String effectiveTo, String status) {
    }

    /**
     * 目录视图对象，仅承载对外展示字段。
     */
    public record InsuranceCatalogView(String catalogId, String regionCode, String policyVersion,
                                       String catalogType, String insuranceCode, String itemCode,
                                       String reimburseGrade, BigDecimal selfPayRatio,
                                       BigDecimal limitAmount, String effectiveFrom,
                                       String effectiveTo, String status) {
    }

    /**
     * 目录分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record InsuranceCatalogPage(List<InsuranceCatalogView> items, int total, int page,
                                       int size, int pages) {
    }

    /**
     * 映射请求体，字段与契约 schema 一一对应。
     */
    public record InsuranceMappingRequest(@NotBlank String regionCode, @NotBlank String policyVersion,
                                          @NotBlank String insuranceCode, String grade) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record SettlementPreviewRequest(String visitId, String chargeId, @NotBlank String regionCode,
                                           String policyVersion) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record SettlementLineView(String chargeLineId, String insuranceCode, String grade,
                                     BigDecimal amount, BigDecimal fundAmount,
                                     BigDecimal selfPayAmount, BigDecimal selfFundAmount,
                                     String rejectReason) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record SettlementPreviewView(boolean preview, BigDecimal totalAmount,
                                        BigDecimal fundAmount, BigDecimal accountAmount,
                                        BigDecimal selfPayAmount, BigDecimal selfFundAmount,
                                        BigDecimal deductibleAmount, BigDecimal reimburseRatio,
                                        String source, List<SettlementLineView> lines) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record SettlementEstimateRequest(String visitId, String chargeId, String regionCode,
                                            String policyVersion) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record SettlementSegmentView(String grade, String label, int lineCount,
                                        BigDecimal amount, BigDecimal policyAmount,
                                        BigDecimal fundAmount, BigDecimal selfPayAmount,
                                        BigDecimal selfFundAmount, BigDecimal reimburseRatio) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record SettlementEstimateView(boolean estimate, String chargeId, String visitId,
                                         String regionCode, String policyVersion,
                                         BigDecimal totalAmount, BigDecimal policyAmount,
                                         BigDecimal nonPolicyAmount, BigDecimal deductibleAmount,
                                         BigDecimal fundAmount, BigDecimal accountAmount,
                                         BigDecimal selfPayAmount, BigDecimal selfFundAmount,
                                         BigDecimal reimburseRatio, String source,
                                         List<SettlementSegmentView> segments,
                                         List<SettlementLineView> lines) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record SettlementCreateRequest(String chargeId, String visitId, @NotBlank String regionCode,
                                          String policyVersion) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record SettlementView(String settlementId, String settlementNo, String visitId,
                                 String chargeId, String patientId, String regionCode,
                                 String policyVersion, BigDecimal totalAmount,
                                 BigDecimal fundAmount, BigDecimal accountAmount,
                                 BigDecimal selfPayAmount, BigDecimal selfFundAmount,
                                 BigDecimal deductibleAmount, BigDecimal reimburseRatio,
                                 String platformSerial, String status, String settledAt,
                                 String voidReason, int revision,
                                 List<SettlementLineView> lines) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record SettlementPage(List<SettlementView> items, int total, int page, int size,
                                 int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record SettlementVoidRequest(String reason) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record ClaimCreateRequest(String periodStart, String periodEnd, String regionCode,
                                     List<String> settlementIds) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record ClaimLineView(String settlementId, BigDecimal amount, BigDecimal fundAmount,
                                String status) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record ClaimView(String claimId, String claimNo, String periodStart, String periodEnd,
                            String regionCode, int settlementCount, BigDecimal totalAmount,
                            BigDecimal fundAmount, String status, String platformBatchNo,
                            String submittedAt, String acceptedAt, String rejectReason, int revision,
                            List<ClaimLineView> lines) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record ClaimPage(List<ClaimView> items, int total, int page, int size, int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record ReceiptCreateRequest(String claimId, BigDecimal amount, String receivedDate,
                                       String bankReference) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record ReceiptView(String receiptId, String receiptNo, String claimId, BigDecimal amount,
                              String receivedDate, BigDecimal unallocatedAmount, String status) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record ReconDiffView(String diffId, String claimId, String settlementId, String diffType,
                                BigDecimal diffAmount, String reason, String status,
                                String resolvedBy, String resolvedAt, String voucherRef) {
    }

    /**
     * 分页记录，作为临床医疗域内部传递的数据载体。
     */
    public record ReconDiffPage(List<ReconDiffView> items, int total, int page, int size, int pages) {
    }

    /**
     * 临床医疗请求体，字段与契约 schema 一一对应。
     */
    public record ReconDiffResolveRequest(String resolution, String reason, String voucherRef) {
    }

    /**
     * 临床医疗视图对象，仅承载对外展示字段。
     */
    public record DrgSimulationView(String visitId, boolean available, String drgCode, String drgName,
                                    BigDecimal weight, BigDecimal estimatedPayment,
                                    BigDecimal feeForServiceAmount, BigDecimal diffAmount,
                                    String source) {
    }
}
