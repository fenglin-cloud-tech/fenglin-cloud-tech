package com.fenglin.cloud.fin.dto;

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

    /**
     * 个税速率记录，作为财务域内部传递的数据载体。
     */
    public record TaxRate(String id, String code, String name, String taxType, BigDecimal rate,
                          String scope, String status, String effectiveFrom, String remark,
                          String createdAt) {
    }

    /**
     * 个税速率请求体，字段与契约 schema 一一对应。
     */
    public record CreateTaxRateRequest(@NotBlank String code, @NotBlank String name, String taxType, BigDecimal rate,
                                       String scope, String status, String effectiveFrom,
                                       String remark) {
    }

    // ---------------------------------------------------------------- 发票池

    /**
     * 个税发票记录，作为财务域内部传递的数据载体。
     */
    public record TaxInvoice(String id, String direction, String invoiceNo, String invoiceCode,
                             String invoiceType, String invoiceDate, String periodNo,
                             String partnerName, String partnerTaxNo, String taxCode,
                             String currency, BigDecimal amountNet, BigDecimal taxRate,
                             BigDecimal taxAmount, BigDecimal totalAmount, String status,
                             String verificationStatus, String verifiedAt, String source,
                             String sourceRef, String remark, String createdAt, String updatedAt) {
    }

    /**
     * 个税发票分页记录，作为财务域内部传递的数据载体。
     */
    public record TaxInvoicePage(List<TaxInvoice> items, int total, int page, int size,
                                 Map<String, Integer> statusCounts, BigDecimal outputTax,
                                 BigDecimal inputTax, BigDecimal netAmount) {
    }

    /**
     * 个税发票请求体，字段与契约 schema 一一对应。
     */
    public record CreateTaxInvoiceRequest(String direction, @NotBlank String invoiceNo, String invoiceCode,
                                          String invoiceType, String invoiceDate,
                                          @NotBlank String partnerName, String partnerTaxNo,
                                          String taxCode, String currency, BigDecimal amountNet,
                                          BigDecimal taxRate, BigDecimal taxAmount, String source,
                                          String sourceRef, String remark) {
    }

    /**
     * 发票请求体，字段与契约 schema 一一对应。
     */
    public record VerifyInvoiceRequest(String result, String message) {
    }

    /**
     * 个税记录，作为财务域内部传递的数据载体。
     */
    public record TaxVerification(String id, String invoiceId, String invoiceNo, String result,
                                  String message, String verifiedBy, String verifiedByName,
                                  String verifiedAt) {
    }

    // ---------------------------------------------------------------- 增值税汇总与预缴

    /**
     * 个税记录，作为财务域内部传递的数据载体。
     */
    public record TaxSummary(String id, String periodNo, BigDecimal outputTax, BigDecimal inputTax,
                             BigDecimal vatPayable, BigDecimal creditCarryForward,
                             BigDecimal surtaxRate, BigDecimal surtaxAmount, BigDecimal citRate,
                             BigDecimal citBase, BigDecimal citAmount, BigDecimal totalPayable,
                             BigDecimal paidAmount, String status, String voucherId,
                             String voucherNo, String remark, String filedBy,
                             String filedByName, String filedAt, String createdAt,
                             String updatedAt) {
    }

    /**
     * 个税分页记录，作为财务域内部传递的数据载体。
     */
    public record TaxSummaryPage(List<TaxSummary> items, int total) {
    }

    /**
     * 个税请求体，字段与契约 schema 一一对应。
     */
    public record GenerateTaxSummaryRequest(String periodNo, BigDecimal citBase,
                                            BigDecimal surtaxRate, BigDecimal citRate,
                                            String remark) {
    }

    // ---------------------------------------------------------------- 税款缴纳与台账

    /**
     * 个税支付记录，作为财务域内部传递的数据载体。
     */
    public record TaxPayment(String id, String paymentNo, String summaryId, String periodNo,
                             String taxType, BigDecimal amount, String paymentDate,
                             String method, String referenceNo, String status, String voucherId,
                             String voucherNo, String remark, String createdAt,
                             String updatedAt) {
    }

    /**
     * 个税支付分页记录，作为财务域内部传递的数据载体。
     */
    public record TaxPaymentPage(List<TaxPayment> items, int total, int page, int size,
                                 Map<String, Integer> statusCounts) {
    }

    /**
     * 个税支付请求体，字段与契约 schema 一一对应。
     */
    public record CreateTaxPaymentRequest(@NotBlank String summaryId, String taxType, BigDecimal amount,
                                          String paymentDate, String method, String referenceNo,
                                          String remark) {
    }

    /**
     * 个税项目记录，作为财务域内部传递的数据载体。
     */
    public record TaxLedgerItem(String id, String periodNo, String taxType, String direction,
                                BigDecimal amount, BigDecimal balanceAmount, String sourceType,
                                String sourceRef, String description, String occurredAt) {
    }

    /**
     * 个税记录，作为财务域内部传递的数据载体。
     */
    public record TaxLedgerReport(String periodNo, int itemCount,
                                  Map<String, BigDecimal> balances,
                                  List<TaxLedgerItem> items) {
    }
}
