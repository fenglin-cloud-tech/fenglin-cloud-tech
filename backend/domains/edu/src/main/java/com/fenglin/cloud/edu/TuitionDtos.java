package com.fenglin.cloud.edu;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 教育收费与退费（FIN-V02）请求体。
 */
final class TuitionDtos {

    private TuitionDtos() {
    }

    record FeeItemRequest(@NotBlank String itemCode, @NotBlank String name, String feeType, String schoolYear,
                          String term, String level, String majorCode, BigDecimal amount,
                          String currency, String taxCode, String invoiceType,
                          Boolean reductionAllowed, String refundRuleCode, @NotBlank String effectiveFrom,
                          @NotBlank String effectiveTo, String status, Integer version) {
    }

    record BillLineRequest(String feeItemId, BigDecimal quantity, BigDecimal unitPrice,
                           BigDecimal amount, String remark) {
    }

    record BillRequest(String studentId, String applicantRef, String term, String billType,
                       String sourceType, String sourceId, @NotBlank String dueDate,
                       List<BillLineRequest> items) {
    }

    record BillBatchRequest(@NotBlank String batchNo, String term, List<String> campusIds,
                            List<String> grades, List<String> majorCodes, List<String> classIds,
                            List<String> studentIds, List<String> feeItemIds, String dueDate,
                            List<String> includeStatuses) {
    }

    record PaymentRequest(@NotBlank String billId, BigDecimal amount, String channel, String channelTradeNo,
                          String paidAt, String operatorId, String remark) {
    }

    record PaymentNotifyRequest(String channel, @NotBlank String channelTradeNo, BigDecimal amount,
                                String paidAt, String result, String failCode, String failReason) {
    }

    record ReceiptRequest(String receiptNo, String receiptType, String remark) {
    }

    record BatchDeductRequest(@NotBlank String batchNo, String term, List<String> billIds,
                              List<String> campusIds, List<String> grades, String deductDate,
                              String remark) {
    }

    record RefundQuoteRequest(@NotBlank String billId, String refundType, String calcMode,
                              String effectiveDate, BigDecimal consumedHours, BigDecimal totalHours,
                              BigDecimal customAmount, @NotBlank String termStartDate) {
    }

    record RefundRequest(String billId, String refundType, String calcMode, String effectiveDate,
                         BigDecimal consumedHours, BigDecimal totalHours, BigDecimal customAmount,
                         String originalPaymentId, String payeeChannel, String payeeAccount,
                         String invoiceAction, List<AdmissionDtos.Attachment> attachments,
                         String reason) {
    }

    record RefundApproveRequest(String decision, String comment) {
    }

    record RefundPaidRequest(String voucherNo, String paidAt, String invoiceAction,
                             String remark) {
    }

    record ReductionRequest(@NotBlank String studentId, String billId, String feeItemId, String term,
                            String reductionType, BigDecimal amount, BigDecimal ratio,
                            @NotBlank String deferToDate, String reason,
                            List<AdmissionDtos.Attachment> evidence) {
    }

    record InvoiceRequest(@NotBlank String paymentId, String invoiceType, String title, String taxNo) {
    }
}
