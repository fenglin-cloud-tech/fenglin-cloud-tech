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
import com.fenglin.cloud.fin.dto.FinArapDtos.ArInvoice;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArInvoicePage;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArReceipt;
import com.fenglin.cloud.fin.dto.FinArapDtos.ArReceiptPage;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateArInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.CreateArReceiptRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.DunningRecord;
import com.fenglin.cloud.fin.dto.FinArapDtos.DunningReport;
import com.fenglin.cloud.fin.dto.FinArapDtos.DunningRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.IssueInvoiceRequest;
import com.fenglin.cloud.fin.dto.FinArapDtos.RecognizeRevenueRequest;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.service.FinReceivableService;

/**
 * 应收与收入接口：销售发票、收入确认、收款、核销、账龄与催收。
 */
@Tag(name = "财务 · FinReceivable")
@RestController
@RequestMapping({"/api/v1/fin/ar", "/api/fin/ar"})
public class FinReceivableController {

    private final FinReceivableService receivableService;

    public FinReceivableController(FinReceivableService receivableService) {
        this.receivableService = receivableService;
    }

    // ---------------------------------------------------------------- 销售发票

    @GetMapping("/invoices")
    @RequirePermission({"fin:ar:read"})
    public ApiResponse<ArInvoicePage> invoices(@RequestParam(required = false) String customerId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String source,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String from,
                                               @RequestParam(required = false) String to,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(receivableService.invoices(customerId, status, source, keyword,
                from, to, page, size));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    @GetMapping("/invoices/{invoiceId}")
    @RequirePermission({"fin:ar:read"})
    public ApiResponse<ArInvoice> invoice(@PathVariable String invoiceId) {
        return ApiResponse.ok(receivableService.invoice(invoiceId));
    }

    /**
     * 创建发票，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @PostMapping("/invoices")
    @RequirePermission({"fin:ar:write"})
    public ApiResponse<ArInvoice> createInvoice(@Valid @RequestBody CreateArInvoiceRequest request) {
        return ApiResponse.ok(receivableService.createInvoice(request));
    }

    @PutMapping("/invoices/{invoiceId}")
    @RequirePermission({"fin:ar:write"})
    public ApiResponse<ArInvoice> updateInvoice(@PathVariable String invoiceId,
                                                @Valid @RequestBody CreateArInvoiceRequest request) {
        return ApiResponse.ok(receivableService.updateInvoice(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/recognize")
    @RequirePermission({"fin:ar:issue"})
    public ApiResponse<ArInvoice> recognizeRevenue(
            @PathVariable String invoiceId,
            @Valid @RequestBody(required = false) RecognizeRevenueRequest request) {
        return ApiResponse.ok(receivableService.recognizeRevenue(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/issue")
    @RequirePermission({"fin:ar:issue"})
    public ApiResponse<ArInvoice> issue(@PathVariable String invoiceId,
                                        @Valid @RequestBody(required = false) IssueInvoiceRequest request) {
        return ApiResponse.ok(receivableService.issue(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/cancel")
    @RequirePermission({"fin:ar:write"})
    public ApiResponse<ArInvoice> cancelInvoice(
            @PathVariable String invoiceId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(receivableService.cancelInvoice(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/void")
    @RequirePermission({"fin:ar:issue"})
    public ApiResponse<ArInvoice> voidInvoice(
            @PathVariable String invoiceId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(receivableService.voidInvoice(invoiceId, request));
    }

    @PostMapping("/invoices/{invoiceId}/dunning")
    @RequirePermission({"fin:ar:write"})
    public ApiResponse<DunningRecord> remind(@PathVariable String invoiceId,
                                             @Valid @RequestBody(required = false) DunningRequest request) {
        return ApiResponse.ok(receivableService.remind(invoiceId, request));
    }

    // ---------------------------------------------------------------- 收款与核销

    @GetMapping("/receipts")
    @RequirePermission({"fin:ar:read"})
    public ApiResponse<ArReceiptPage> receipts(@RequestParam(required = false) String customerId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(receivableService.receipts(customerId, status, keyword, page, size));
    }

    /**
     * 处理相关数据，入参依次为receiptId 入参。
     *
     * @param receiptId receiptId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/receipts/{receiptId}")
    @RequirePermission({"fin:ar:read"})
    public ApiResponse<ArReceipt> receipt(@PathVariable String receiptId) {
        return ApiResponse.ok(receivableService.receipt(receiptId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/receipts")
    @RequirePermission({"fin:ar:receipt"})
    public ApiResponse<ArReceipt> createReceipt(@Valid @RequestBody CreateArReceiptRequest request) {
        return ApiResponse.ok(receivableService.createReceipt(request));
    }

    @PostMapping("/receipts/{receiptId}/confirm")
    @RequirePermission({"fin:ar:receipt"})
    public ApiResponse<ArReceipt> confirmReceipt(
            @PathVariable String receiptId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(receivableService.confirmReceipt(receiptId, request));
    }

    @PostMapping("/receipts/{receiptId}/allocations")
    @RequirePermission({"fin:ar:receipt"})
    public ApiResponse<ArReceipt> allocate(@PathVariable String receiptId,
                                           @Valid @RequestBody AllocationRequest request) {
        return ApiResponse.ok(receivableService.allocate(receiptId, request));
    }

    // ---------------------------------------------------------------- 账龄与催收

    @GetMapping("/aging")
    @RequirePermission({"fin:ar:read"})
    public ApiResponse<AgingReport> aging(@RequestParam(required = false) String customerId,
                                          @RequestParam(required = false) String asOf) {
        return ApiResponse.ok(receivableService.aging(customerId, asOf));
    }

    @GetMapping("/dunning")
    @RequirePermission({"fin:ar:read"})
    public ApiResponse<DunningReport> dunning(@RequestParam(required = false) String asOf,
                                              @RequestParam(required = false) String level,
                                              @RequestParam(required = false) Integer minDaysOverdue) {
        return ApiResponse.ok(receivableService.dunning(asOf, level, minDaysOverdue));
    }
}
