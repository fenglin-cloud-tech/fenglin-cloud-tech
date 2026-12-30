package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 税务与发票接口出参/入参：与 ecosystem/contracts/openapi/fin.yaml 的税务 schema 一一对应。
 */
public final class FinTaxDtos {

    private FinTaxDtos() {
    }

    // ---------------------------------------------------------------- 税率与税码

    public record TaxRate(String id, String code, String name, String taxType, BigDecimal rate,
                          String scope, String status, String effectiveFrom, String remark,
                          String createdAt) {
    }

    public record CreateTaxRateRequest(@NotBlank String code, @NotBlank String name, String taxType, BigDecimal rate,
                                       String scope, String status, String effectiveFrom,
                                       String remark) {
    }

    // ---------------------------------------------------------------- 发票池

    public record TaxInvoice(String id, String direction, String invoiceNo, String invoiceCode,
                             String invoiceType, String invoiceDate, String periodNo,
                             String partnerName, String partnerTaxNo, String taxCode,
                             String currency, BigDecimal amountNet, BigDecimal taxRate,
                             BigDecimal taxAmount, BigDecimal totalAmount, String status,
                             String verificationStatus, String verifiedAt, String source,
                             String sourceRef, String remark, String createdAt, String updatedAt) {
    }

    public record TaxInvoicePage(List<TaxInvoice> items, int total, int page, int size,
                                 Map<String, Integer> statusCounts, BigDecimal outputTax,
                                 BigDecimal inputTax, BigDecimal netAmount) {
    }

    public record CreateTaxInvoiceRequest(String direction, @NotBlank String invoiceNo, String invoiceCode,
                                          String invoiceType, String invoiceDate,
                                          @NotBlank String partnerName, String partnerTaxNo,
                                          String taxCode, String currency, BigDecimal amountNet,
                                          BigDecimal taxRate, BigDecimal taxAmount, String source,
                                          String sourceRef, String remark) {
    }

    public record VerifyInvoiceRequest(String result, String message) {
    }

    public record TaxVerification(String id, String invoiceId, String invoiceNo, String result,
                                  String message, String verifiedBy, String verifiedByName,
                                  String verifiedAt) {
    }

    // ---------------------------------------------------------------- 增值税汇总与预缴

    public record TaxSummary(String id, String periodNo, BigDecimal outputTax, BigDecimal inputTax,
                             BigDecimal vatPayable, BigDecimal creditCarryForward,
                             BigDecimal surtaxRate, BigDecimal surtaxAmount, BigDecimal citRate,
                             BigDecimal citBase, BigDecimal citAmount, BigDecimal totalPayable,
                             BigDecimal paidAmount, String status, String voucherId,
                             String voucherNo, String remark, String filedBy,
                             String filedByName, String filedAt, String createdAt,
                             String updatedAt) {
    }

    public record TaxSummaryPage(List<TaxSummary> items, int total) {
    }

    public record GenerateTaxSummaryRequest(String periodNo, BigDecimal citBase,
                                            BigDecimal surtaxRate, BigDecimal citRate,
                                            String remark) {
    }

    // ---------------------------------------------------------------- 税款缴纳与台账

    public record TaxPayment(String id, String paymentNo, String summaryId, String periodNo,
                             String taxType, BigDecimal amount, String paymentDate,
                             String method, String referenceNo, String status, String voucherId,
                             String voucherNo, String remark, String createdAt,
                             String updatedAt) {
    }

    public record TaxPaymentPage(List<TaxPayment> items, int total, int page, int size,
                                 Map<String, Integer> statusCounts) {
    }

    public record CreateTaxPaymentRequest(@NotBlank String summaryId, String taxType, BigDecimal amount,
                                          String paymentDate, String method, String referenceNo,
                                          String remark) {
    }

    public record TaxLedgerItem(String id, String periodNo, String taxType, String direction,
                                BigDecimal amount, BigDecimal balanceAmount, String sourceType,
                                String sourceRef, String description, String occurredAt) {
    }

    public record TaxLedgerReport(String periodNo, int itemCount,
                                  Map<String, BigDecimal> balances,
                                  List<TaxLedgerItem> items) {
    }
}
