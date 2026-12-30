package com.fenglin.cloud.fin.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.fin.dto.FinArapDtos.AgingReport;
import com.fenglin.cloud.fin.dto.FinArapDtos.AllocationRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApInvoice;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApInvoicePage;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApPayment;
import com.fenglin.cloud.fin.dto.FinArapDtos.ApPaymentPage;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateApInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateApPaymentRequest;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.service.FinPayableService;

/**
 * 应付与结算接口：采购发票、付款、核销、账龄与预付款。
 */
@Tag(name = "财务 · FinPayable")
@RestController
@RequestMapping({"/api/v1/fin/ap", "/api/fin/ap"})
public class FinPayableController {

    private final FinPayableService payableService;

    public FinPayableController(FinPayableService payableService) {
        this.payableService = payableService;
    }

    // ---------------------------------------------------------------- 采购发票

    @GetMapping("/invoices")
    @RequirePermission({"fin:ap:read"})
    public ApiResponse<ApInvoicePage> invoices(@RequestParam(required = false) String supplierId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String source,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String from,
                                               @RequestParam(required = false) String to,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(payableService.invoices(supplierId, status, source, keyword, from,
                to, page, size));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    @GetMapping("/invoices/{invoiceId}")
    @RequirePermission({"fin:ap:read"})
    public ApiResponse<ApInvoice> invoice(@PathVariable String invoiceId) {
        return ApiResponse.ok(payableService.invoice(invoiceId));
    }

    /**
     * 创建发票，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @PostMapping("/invoices")
    @RequirePermission({"fin:ap:write"})
    public ApiResponse<ApInvoice> createInvoice(@Valid @RequestBody CreateApInvoiceRequest request) {
        return ApiResponse.ok(payableService.createInvoice(request));
    }

    @PutMapping("/invoices/{invoiceId}")
    @RequirePermission({"fin:ap:write"})
    public ApiResponse<ApInvoice> updateInvoice(@PathVariable String invoiceId,
                                                @Valid @RequestBody CreateApInvoiceRequest request) {
        return ApiResponse.ok(payableService.updateInvoice(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/register")
    @RequirePermission({"fin:ap:register"})
    public ApiResponse<ApInvoice> register(@PathVariable String invoiceId,
                                           @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(payableService.register(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/cancel")
    @RequirePermission({"fin:ap:write"})
    public ApiResponse<ApInvoice> cancelInvoice(
            @PathVariable String invoiceId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(payableService.cancelInvoice(invoiceId, request));
    }

    // ---------------------------------------------------------------- 付款与核销

    @GetMapping("/payments")
    @RequirePermission({"fin:ap:read"})
    public ApiResponse<ApPaymentPage> payments(@RequestParam(required = false) String supplierId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(payableService.payments(supplierId, status, keyword, page, size));
    }

    /**
     * 处理支付，入参依次为支付。
     *
     * @param paymentId 支付
     *
     * @return 支付
     */
    @GetMapping("/payments/{paymentId}")
    @RequirePermission({"fin:ap:read"})
    public ApiResponse<ApPayment> payment(@PathVariable String paymentId) {
        return ApiResponse.ok(payableService.payment(paymentId));
    }

    /**
     * 创建支付，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @PostMapping("/payments")
    @RequirePermission({"fin:ap:payment"})
    public ApiResponse<ApPayment> createPayment(@Valid @RequestBody CreateApPaymentRequest request) {
        return ApiResponse.ok(payableService.createPayment(request));
    }

    @PostMapping("/payments/{paymentId}/confirm")
    @RequirePermission({"fin:ap:payment"})
    public ApiResponse<ApPayment> confirmPayment(
            @PathVariable String paymentId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(payableService.confirmPayment(paymentId, request));
    }

    @PostMapping("/payments/{paymentId}/allocations")
    @RequirePermission({"fin:ap:payment"})
    public ApiResponse<ApPayment> allocate(@PathVariable String paymentId,
                                           @Valid @RequestBody AllocationRequest request) {
        return ApiResponse.ok(payableService.allocate(paymentId, request));
    }

    // ---------------------------------------------------------------- 账龄

    @GetMapping("/aging")
    @RequirePermission({"fin:ap:read"})
    public ApiResponse<AgingReport> aging(@RequestParam(required = false) String supplierId,
                                          @RequestParam(required = false) String asOf) {
        return ApiResponse.ok(payableService.aging(supplierId, asOf));
    }
}
