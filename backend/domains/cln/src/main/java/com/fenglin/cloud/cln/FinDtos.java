package com.fenglin.cloud.cln;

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

    public record MedicalItemRequest(@NotBlank String itemCode, @NotBlank String itemName, String category, String spec,
                                     String unit, BigDecimal currentPrice,
                                     String insuranceCategory, BigDecimal taxRate, String status,
                                     Integer version) {
    }

    public record MedicalItemView(String itemId, String itemCode, String itemName, String category,
                                  String spec, String unit, BigDecimal currentPrice,
                                  String insuranceCategory, BigDecimal taxRate, String status,
                                  int version) {
    }

    public record MedicalItemPage(List<MedicalItemView> items, int total, int page, int size,
                                  int pages) {
    }

    public record MedicalItemPriceRequest(BigDecimal price, String effectiveFrom) {
    }

    public record MedicalItemPriceView(String priceId, String itemId, BigDecimal price,
                                       String effectiveFrom, String effectiveTo, int version) {
    }

    // ---------------------------------------------------------------- 收费单、试算与收款

    public record ChargeLineRequest(String itemId, BigDecimal quantity) {
    }

    public record ChargeCreateRequest(String visitId, String registrationId, @NotBlank String patientId,
                                      String source, String campusId,
                                      List<ChargeLineRequest> lines) {
    }

    public record DraftLinesRequest(String visitId, List<String> orderIds, String campusId) {
    }

    public record ChargeLineView(String lineId, String sourceOrderId, String itemId, String itemCode,
                                 String itemName, BigDecimal quantity, BigDecimal unitPrice,
                                 BigDecimal amount, String insuranceCategory,
                                 BigDecimal selfPayRatio, String status) {
    }

    public record ChargeView(String chargeId, String chargeNo, String visitId, String registrationId,
                             String patientId, String campusId, String source,
                             BigDecimal totalAmount, BigDecimal discountAmount,
                             BigDecimal insuranceAmount, BigDecimal selfPayAmount,
                             BigDecimal paidAmount, BigDecimal refundedAmount, String status,
                             String paymentMethod, String invoiceStatus, String invoiceNo,
                             String paidAt, int version, List<ChargeLineView> lines) {
    }

    public record ChargePage(List<ChargeView> items, int total, int page, int size, int pages) {
    }

    public record ChargePreviewRequest(String regionCode, String policyVersion) {
    }

    public record ChargePreview(String chargeId, BigDecimal totalAmount, BigDecimal insuranceAmount,
                                BigDecimal selfPayAmount, BigDecimal personalAccountAmount,
                                BigDecimal roundingAdjustment, List<ChargeLineView> lines) {
    }

    public record PaymentLine(String method, BigDecimal amount, String transactionNo) {
    }

    public record ChargePayRequest(List<PaymentLine> payments, Boolean invoiceRequested,
                                   String remark) {
    }

    public record InvoiceReference(String status, String invoiceNo) {
    }

    public record ChargePayResult(String chargeId, String chargeNo, String status,
                                  BigDecimal totalAmount, BigDecimal paidAmount,
                                  BigDecimal insuranceAmount, BigDecimal selfPayAmount,
                                  InvoiceReference invoice, String paidAt) {
    }

    public record ChargeCancelRequest(String reason) {
    }

    public record RefundCreateRequest(BigDecimal amount, List<String> lines, @NotBlank String reason,
                                      String refundMethod) {
    }

    public record RefundView(String refundId, String refundNo, String chargeId, String visitId,
                             String patientId, BigDecimal amount, String reason, String status,
                             String requestedBy, String approvedBy, String refundedAt,
                             String createdAt) {
    }

    public record RefundPage(List<RefundView> items, int total, int page, int size, int pages) {
    }

    public record RefundApproveRequest(Boolean approved, String comment) {
    }

    public record InvoiceRequest(String invoiceType, String buyerTitle) {
    }

    public record InvoiceResult(String chargeId, String invoiceStatus, String invoiceNo) {
    }

    public record DayCloseRequest(String closeDate, String cashierId, BigDecimal differenceAmount,
                                  String differenceReason) {
    }

    public record DayCloseView(String dayCloseId, String closeNo, String campusId, String cashierId,
                               String closeDate, int chargeCount, BigDecimal totalAmount,
                               BigDecimal cashAmount, BigDecimal electronicAmount,
                               BigDecimal refundAmount, BigDecimal differenceAmount,
                               String differenceReason, String status, String confirmedAt) {
    }

    public record DayClosePage(List<DayCloseView> items, int total, int page, int size, int pages) {
    }

    // ---------------------------------------------------------------- 医保目录与结算

    public record InsuranceCatalogRequest(@NotBlank String regionCode, @NotBlank String policyVersion,
                                          String catalogType, @NotBlank String insuranceCode, String itemCode,
                                          String reimburseGrade, BigDecimal selfPayRatio,
                                          BigDecimal limitAmount, String effectiveFrom,
                                          String effectiveTo, String status) {
    }

    public record InsuranceCatalogView(String catalogId, String regionCode, String policyVersion,
                                       String catalogType, String insuranceCode, String itemCode,
                                       String reimburseGrade, BigDecimal selfPayRatio,
                                       BigDecimal limitAmount, String effectiveFrom,
                                       String effectiveTo, String status) {
    }

    public record InsuranceCatalogPage(List<InsuranceCatalogView> items, int total, int page,
                                       int size, int pages) {
    }

    public record InsuranceMappingRequest(@NotBlank String regionCode, @NotBlank String policyVersion,
                                          @NotBlank String insuranceCode, String grade) {
    }

    public record SettlementPreviewRequest(String visitId, String chargeId, @NotBlank String regionCode,
                                           String policyVersion) {
    }

    public record SettlementLineView(String chargeLineId, String insuranceCode, String grade,
                                     BigDecimal amount, BigDecimal fundAmount,
                                     BigDecimal selfPayAmount, BigDecimal selfFundAmount,
                                     String rejectReason) {
    }

    public record SettlementPreviewView(boolean preview, BigDecimal totalAmount,
                                        BigDecimal fundAmount, BigDecimal accountAmount,
                                        BigDecimal selfPayAmount, BigDecimal selfFundAmount,
                                        BigDecimal deductibleAmount, BigDecimal reimburseRatio,
                                        String source, List<SettlementLineView> lines) {
    }

    public record SettlementEstimateRequest(String visitId, String chargeId, String regionCode,
                                            String policyVersion) {
    }

    public record SettlementSegmentView(String grade, String label, int lineCount,
                                        BigDecimal amount, BigDecimal policyAmount,
                                        BigDecimal fundAmount, BigDecimal selfPayAmount,
                                        BigDecimal selfFundAmount, BigDecimal reimburseRatio) {
    }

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

    public record SettlementCreateRequest(String chargeId, String visitId, @NotBlank String regionCode,
                                          String policyVersion) {
    }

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

    public record SettlementPage(List<SettlementView> items, int total, int page, int size,
                                 int pages) {
    }

    public record SettlementVoidRequest(String reason) {
    }

    public record ClaimCreateRequest(String periodStart, String periodEnd, String regionCode,
                                     List<String> settlementIds) {
    }

    public record ClaimLineView(String settlementId, BigDecimal amount, BigDecimal fundAmount,
                                String status) {
    }

    public record ClaimView(String claimId, String claimNo, String periodStart, String periodEnd,
                            String regionCode, int settlementCount, BigDecimal totalAmount,
                            BigDecimal fundAmount, String status, String platformBatchNo,
                            String submittedAt, String acceptedAt, String rejectReason, int revision,
                            List<ClaimLineView> lines) {
    }

    public record ClaimPage(List<ClaimView> items, int total, int page, int size, int pages) {
    }

    public record ReceiptCreateRequest(String claimId, BigDecimal amount, String receivedDate,
                                       String bankReference) {
    }

    public record ReceiptView(String receiptId, String receiptNo, String claimId, BigDecimal amount,
                              String receivedDate, BigDecimal unallocatedAmount, String status) {
    }

    public record ReconDiffView(String diffId, String claimId, String settlementId, String diffType,
                                BigDecimal diffAmount, String reason, String status,
                                String resolvedBy, String resolvedAt, String voucherRef) {
    }

    public record ReconDiffPage(List<ReconDiffView> items, int total, int page, int size, int pages) {
    }

    public record ReconDiffResolveRequest(String resolution, String reason, String voucherRef) {
    }

    public record DrgSimulationView(String visitId, boolean available, String drgCode, String drgName,
                                    BigDecimal weight, BigDecimal estimatedPayment,
                                    BigDecimal feeForServiceAmount, BigDecimal diffAmount,
                                    String source) {
    }
}
