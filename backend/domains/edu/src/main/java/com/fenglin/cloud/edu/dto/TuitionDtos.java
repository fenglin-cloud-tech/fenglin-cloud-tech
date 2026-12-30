package com.fenglin.cloud.edu.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 教育收费与退费（FIN-V02）请求体。
 */
public final class TuitionDtos {

    private TuitionDtos() {
    }

    /**
     * FeeItemRequest 类型。
     */
    public record FeeItemRequest(@NotBlank String itemCode, @NotBlank String name, String feeType, String schoolYear,
                          String term, String level, String majorCode, BigDecimal amount,
                          String currency, String taxCode, String invoiceType,
                          Boolean reductionAllowed, String refundRuleCode, String effectiveFrom,
                          String effectiveTo, String status, Integer version) {
    }

    /**
     * BillLineRequest 类型。
     */
    public record BillLineRequest(String feeItemId, BigDecimal quantity, BigDecimal unitPrice,
                           BigDecimal amount, String remark) {
    }

    /**
     * BillRequest 类型。
     */
    public record BillRequest(String studentId, String applicantRef, String term, String billType,
                       String sourceType, String sourceId, @NotBlank String dueDate,
                       List<BillLineRequest> items) {
    }

    /**
     * BillBatchRequest 类型。
     */
    public record BillBatchRequest(@NotBlank String batchNo, String term, List<String> campusIds,
                            List<String> grades, List<String> majorCodes, List<String> classIds,
                            List<String> studentIds, List<String> feeItemIds, String dueDate,
                            List<String> includeStatuses) {
    }

    /**
     * PaymentRequest 类型。
     */
    public record PaymentRequest(@NotBlank String billId, BigDecimal amount, String channel, String channelTradeNo,
                          String paidAt, String operatorId, String remark) {
    }

    /**
     * PaymentNotifyRequest 类型。
     */
    public record PaymentNotifyRequest(String channel, @NotBlank String channelTradeNo, BigDecimal amount,
                                String paidAt, String result, String failCode, String failReason) {
    }

    /**
     * ReceiptRequest 类型。
     */
    public record ReceiptRequest(String receiptNo, String receiptType, String remark) {
    }

    /**
     * BatchDeductRequest 类型。
     */
    public record BatchDeductRequest(@NotBlank String batchNo, String term, List<String> billIds,
                              List<String> campusIds, List<String> grades, String deductDate,
                              String remark) {
    }

    /**
     * RefundQuoteRequest 类型。
     */
    public record RefundQuoteRequest(@NotBlank String billId, String refundType, String calcMode,
                              String effectiveDate, BigDecimal consumedHours, BigDecimal totalHours,
                              BigDecimal customAmount, String termStartDate) {
    }

    /**
     * RefundRequest 类型。
     */
    public record RefundRequest(String billId, String refundType, String calcMode, String effectiveDate,
                         BigDecimal consumedHours, BigDecimal totalHours, BigDecimal customAmount,
                         String originalPaymentId, String payeeChannel, String payeeAccount,
                         String invoiceAction, List<AdmissionDtos.Attachment> attachments,
                         String reason) {
    }

    /**
     * RefundApproveRequest 类型。
     */
    public record RefundApproveRequest(String decision, String comment) {
    }

    /**
     * RefundPaidRequest 类型。
     */
    public record RefundPaidRequest(String voucherNo, String paidAt, String invoiceAction,
                             String remark) {
    }

    /**
     * ReductionRequest 类型。
     */
    public record ReductionRequest(@NotBlank String studentId, String billId, String feeItemId, String term,
                            String reductionType, BigDecimal amount, BigDecimal ratio,
                            @NotBlank String deferToDate, String reason,
                            List<AdmissionDtos.Attachment> evidence) {
    }

    /**
     * InvoiceRequest 类型。
     */
    public record InvoiceRequest(@NotBlank String paymentId, String invoiceType, String title, String taxNo) {
    }
}
