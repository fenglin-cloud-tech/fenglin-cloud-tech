package com.fenglin.cloud.fin.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.CreateTaxInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.CreateTaxPaymentRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.CreateTaxRateRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.GenerateTaxSummaryRequest;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxInvoice;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxInvoicePage;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxLedgerReport;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxPayment;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxPaymentPage;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxRate;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxSummary;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxSummaryPage;
import com.fenglin.cloud.fin.dto.FinTaxDtos.TaxVerification;
import com.fenglin.cloud.fin.dto.FinTaxDtos.VerifyInvoiceRequest;
import com.fenglin.cloud.fin.service.FinTaxService;

/**
 * 税务与发票接口：税率税码、发票池、发票查验、增值税汇总与申报、税款缴纳与税务台账。
 */
@Tag(name = "财务 · FinTax")
@RestController
@RequestMapping({"/api/v1/fin/tax", "/api/fin/tax"})
public class FinTaxController {

    private final FinTaxService taxService;

    public FinTaxController(FinTaxService taxService) {
        this.taxService = taxService;
    }

    @GetMapping("/rates")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<List<TaxRate>> rates() {
        return ApiResponse.ok(taxService.rates());
    }

    /**
     * 创建速率，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 速率
     */
    @PostMapping("/rates")
    @RequirePermission({"fin:tax:write"})
    public ApiResponse<TaxRate> createRate(@Valid @RequestBody CreateTaxRateRequest request) {
        return ApiResponse.ok(taxService.createRate(request));
    }

    @GetMapping("/invoices")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<TaxInvoicePage> invoices(@RequestParam(required = false) String direction,
                                                @RequestParam(required = false) String period,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        return ApiResponse.ok(taxService.invoices(direction, period, status, keyword, page, size));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    @GetMapping("/invoices/{invoiceId}")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<TaxInvoice> invoice(@PathVariable String invoiceId) {
        return ApiResponse.ok(taxService.invoice(invoiceId));
    }

    /**
     * 创建发票，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @PostMapping("/invoices")
    @RequirePermission({"fin:tax:write"})
    public ApiResponse<TaxInvoice> createInvoice(@Valid @RequestBody CreateTaxInvoiceRequest request) {
        return ApiResponse.ok(taxService.createInvoice(request));
    }

    @PostMapping("/invoices/{invoiceId}/verify")
    @RequirePermission({"fin:tax:file"})
    public ApiResponse<TaxVerification> verify(@PathVariable String invoiceId,
                                               @Valid @RequestBody(required = false)
                                               VerifyInvoiceRequest request) {
        return ApiResponse.ok(taxService.verify(invoiceId, request));
    }

    @GetMapping("/summaries")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<TaxSummaryPage> summaries(@RequestParam(required = false) String period,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(taxService.summaries(period, status));
    }

    /**
     * 处理相关数据，入参依次为summaryId 入参。
     *
     * @param summaryId summaryId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/summaries/{summaryId}")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<TaxSummary> summary(@PathVariable String summaryId) {
        return ApiResponse.ok(taxService.summary(summaryId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/summaries")
    @RequirePermission({"fin:tax:write"})
    public ApiResponse<TaxSummary> generate(@Valid @RequestBody GenerateTaxSummaryRequest request) {
        return ApiResponse.ok(taxService.generate(request));
    }

    @PostMapping("/summaries/{summaryId}/file")
    @RequirePermission({"fin:tax:file"})
    public ApiResponse<TaxSummary> file(@PathVariable String summaryId,
                                        @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(taxService.file(summaryId, request));
    }

    @GetMapping("/payments")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<TaxPaymentPage> payments(@RequestParam(required = false) String summaryId,
                                                @RequestParam(required = false) String period,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        return ApiResponse.ok(taxService.payments(summaryId, period, status, page, size));
    }

    /**
     * 处理支付，入参依次为支付。
     *
     * @param paymentId 支付
     *
     * @return 支付
     */
    @GetMapping("/payments/{paymentId}")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<TaxPayment> payment(@PathVariable String paymentId) {
        return ApiResponse.ok(taxService.payment(paymentId));
    }

    /**
     * 创建支付，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @PostMapping("/payments")
    @RequirePermission({"fin:tax:write"})
    public ApiResponse<TaxPayment> createPayment(@Valid @RequestBody CreateTaxPaymentRequest request) {
        return ApiResponse.ok(taxService.createPayment(request));
    }

    @PostMapping("/payments/{paymentId}/confirm")
    @RequirePermission({"fin:tax:file"})
    public ApiResponse<TaxPayment> confirmPayment(
            @PathVariable String paymentId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(taxService.confirmPayment(paymentId, request));
    }

    @GetMapping("/ledger")
    @RequirePermission({"fin:tax:read"})
    public ApiResponse<TaxLedgerReport> ledger(@RequestParam(required = false) String period,
                                               @RequestParam(required = false) String taxType) {
        return ApiResponse.ok(taxService.ledger(period, taxType));
    }
}
