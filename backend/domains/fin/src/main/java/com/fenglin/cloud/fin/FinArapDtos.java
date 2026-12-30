package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 应收应付接口出参/入参：与 ecosystem/contracts/openapi/fin.yaml 的 AR/AP schema 一一对应。
 */
public final class FinArapDtos {

    private FinArapDtos() {
    }

    // ---------------------------------------------------------------- 往来单位

    public record Partner(String id, String type, String code, String name, String taxNo,
                          BigDecimal creditLimit, int creditDays, String contactName,
                          String contactPhone, String contactEmail, String status,
                          String sourceSystem, String remark, String createdAt,
                          String updatedAt) {
    }

    public record PartnerPage(List<Partner> items, int total, int page, int size) {
    }

    public record CreatePartnerRequest(String type, @NotBlank String code, @NotBlank String name, String taxNo,
                                       BigDecimal creditLimit, Integer creditDays,
                                       String contactName, String contactPhone,
                                       String contactEmail, String status, String remark) {
    }

    public record UpdatePartnerRequest(String name, String taxNo, BigDecimal creditLimit,
                                       Integer creditDays, String contactName,
                                       String contactPhone, String contactEmail, String status,
                                       String remark) {
    }

    // ---------------------------------------------------------------- 应收

    public record ArCreditSummary(String customerId, BigDecimal creditLimit,
                                  BigDecimal exposure, BigDecimal available, boolean exceeded) {
    }

    public record ArInvoice(String id, String invoiceNo, String invoiceDate, String dueDate,
                            String customerId, String customerCode, String customerName,
                            String source, String sourceRef, String contractNo, String currency,
                            BigDecimal amountNet, BigDecimal taxRate, BigDecimal taxAmount,
                            BigDecimal totalAmount, BigDecimal receivedAmount,
                            BigDecimal outstandingAmount, String status, String revenueStatus,
                            String revenueRecognizedAt, boolean creditOverridden,
                            String description, String voucherId, String voucherNo,
                            List<ArAllocation> allocations, String createdAt, String updatedAt) {
    }

    public record ArInvoicePage(List<ArInvoice> items, int total, int page, int size,
                                Map<String, Integer> statusCounts, ArCreditSummary credit) {
    }

    public record CreateArInvoiceRequest(String invoiceDate, String dueDate, @NotBlank String customerId,
                                         String source, String sourceRef, String contractNo,
                                         String currency, BigDecimal amountNet, BigDecimal taxRate,
                                         BigDecimal taxAmount, String description) {
    }

    public record RecognizeRevenueRequest(String revenueDate, String comment) {
    }

    public record IssueInvoiceRequest(Boolean overrideCreditLimit, String comment) {
    }

    public record ArReceipt(String id, String receiptNo, String receiptDate, String customerId,
                            String customerCode, String customerName, String currency,
                            BigDecimal amount, BigDecimal allocatedAmount,
                            BigDecimal unallocatedAmount, String method, String referenceNo,
                            String status, String voucherId, String voucherNo, String remark,
                            List<ArAllocation> allocations, String createdAt, String updatedAt) {
    }

    public record ArReceiptPage(List<ArReceipt> items, int total, int page, int size,
                                Map<String, Integer> statusCounts) {
    }

    public record CreateArReceiptRequest(String receiptDate, @NotBlank String customerId, BigDecimal amount,
                                         String method, String referenceNo, String currency,
                                         String remark) {
    }

    public record AllocationLineRequest(String invoiceId, BigDecimal amount) {
    }

    public record AllocationRequest(List<AllocationLineRequest> allocations, String comment) {
    }

    public record ArAllocation(String id, String receiptId, String receiptNo, String invoiceId,
                               String invoiceNo, BigDecimal amount, String allocatedBy,
                               String allocatedUserName, String allocatedAt) {
    }

    public record AgingBucket(String code, String label, BigDecimal amount, int count) {
    }

    public record AgingPartnerRow(String partnerId, String partnerCode, String partnerName,
                                  BigDecimal notDue, BigDecimal days1To30,
                                  BigDecimal days31To60, BigDecimal days61To90,
                                  BigDecimal above90, BigDecimal total) {
    }

    public record AgingReport(String direction, String asOf, int invoiceCount,
                              BigDecimal totalOutstanding, List<AgingBucket> buckets,
                              List<AgingPartnerRow> partners) {
    }

    public record DunningItem(String invoiceId, String invoiceNo, String partnerId,
                              String partnerCode, String partnerName, String dueDate,
                              int daysOverdue, BigDecimal outstandingAmount, String level,
                              String lastRemindedAt) {
    }

    public record DunningReport(String asOf, String level, int count, BigDecimal totalOverdue,
                                List<DunningItem> items) {
    }

    public record DunningRequest(String level, String channel, String note) {
    }

    public record DunningRecord(String id, String invoiceId, String level, String channel,
                                String note, String remindedBy, String remindedByName,
                                String remindedAt) {
    }

    // ---------------------------------------------------------------- 应付

    public record ApInvoice(String id, String invoiceNo, String invoiceDate, String dueDate,
                            String supplierId, String supplierCode, String supplierName,
                            String source, String sourceRef, String currency,
                            BigDecimal amountNet, BigDecimal taxRate, BigDecimal taxAmount,
                            BigDecimal totalAmount, BigDecimal paidAmount,
                            BigDecimal outstandingAmount, String expenseAccountCode,
                            String status, String description, String voucherId,
                            String voucherNo, List<ApAllocation> allocations, String createdAt,
                            String updatedAt) {
    }

    public record ApInvoicePage(List<ApInvoice> items, int total, int page, int size,
                                Map<String, Integer> statusCounts) {
    }

    public record CreateApInvoiceRequest(String invoiceDate, String dueDate, @NotBlank String supplierId,
                                         String source, String sourceRef, String currency,
                                         BigDecimal amountNet, BigDecimal taxRate,
                                         BigDecimal taxAmount, String expenseAccountCode,
                                         String description) {
    }

    public record ApPayment(String id, String paymentNo, String paymentDate, String supplierId,
                            String supplierCode, String supplierName, String currency,
                            BigDecimal amount, BigDecimal allocatedAmount,
                            BigDecimal unallocatedAmount, String paymentType, String method,
                            String referenceNo, String status, String voucherId, String voucherNo,
                            String remark, List<ApAllocation> allocations, String createdAt,
                            String updatedAt) {
    }

    public record ApPaymentPage(List<ApPayment> items, int total, int page, int size,
                                Map<String, Integer> statusCounts) {
    }

    public record CreateApPaymentRequest(String paymentDate, @NotBlank String supplierId, BigDecimal amount,
                                         String paymentType, String method, String referenceNo,
                                         String currency, String remark) {
    }

    public record ApAllocation(String id, String paymentId, String paymentNo, String invoiceId,
                               String invoiceNo, BigDecimal amount, String offsetVoucherId,
                               String offsetVoucherNo, String allocatedBy,
                               String allocatedUserName, String allocatedAt) {
    }
}
