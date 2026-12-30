package com.fenglin.cloud.edu.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.PublicEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.edu.dto.AcademicDtos;
import com.fenglin.cloud.edu.dto.TuitionDtos.BatchDeductRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.BillBatchRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.BillRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.FeeItemRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.InvoiceRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.PaymentNotifyRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.PaymentRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.ReceiptRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.ReductionRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.RefundApproveRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.RefundPaidRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.RefundQuoteRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.RefundRequest;
import com.fenglin.cloud.edu.service.EduErrors;
import com.fenglin.cloud.edu.service.EduIdempotency;
import com.fenglin.cloud.edu.service.EduSupport;
import com.fenglin.cloud.edu.service.TuitionService;

/**
 * 教育收费与退费接口（FIN-V02）：/api/fin/education/**。
 */
@Tag(name = "教育 · Tuition")
@RestController
@RequestMapping({"/api/v1/fin/education", "/api/fin/education"})
public class TuitionController {

    private final TuitionService tuitionService;
    private final EduIdempotency idempotency;

    TuitionController(TuitionService tuitionService, EduIdempotency idempotency) {
        this.tuitionService = tuitionService;
        this.idempotency = idempotency;
    }

    // ---------------------------------------------------------------- 收费项目

    @PostMapping("/fee-items")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> createFeeItem(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody FeeItemRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.fee-item.create", key, request, Map.class,
                () -> tuitionService.createFeeItem(request)));
    }

    @GetMapping("/fee-items")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> feeItems(@RequestParam(required = false) String term,
                                        @RequestParam(required = false) String level,
                                        @RequestParam(required = false) String majorCode,
                                        @RequestParam(required = false) String feeType,
                                        @RequestParam(required = false) String page,
                                        @RequestParam(required = false) String size) {
        return ApiResponse.ok(tuitionService.listFeeItems(term, level, majorCode, feeType, page,
                size));
    }

    @PatchMapping("/fee-items/{itemId}")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> updateFeeItem(
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @PathVariable String itemId, @Valid @RequestBody FeeItemRequest request) {
        return ApiResponse.ok(tuitionService.updateFeeItem(itemId, request, parseVersion(ifMatch)));
    }

    // ---------------------------------------------------------------- 账单

    @PostMapping("/bills")
    @RequirePermission("fin:education:bill")
    public ApiResponse<Object> createBill(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody BillRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.bill.create", key, request, Map.class,
                () -> tuitionService.createBill(request)));
    }

    @GetMapping("/bills")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> bills(@RequestParam(required = false) String studentId,
                                     @RequestParam(required = false) String term,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) String paymentStatus,
                                     @RequestParam(required = false) String campusId,
                                     @RequestParam(required = false) String page,
                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(tuitionService.listBills(studentId, term, status, paymentStatus,
                campusId, page, size));
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/bills/{billId}")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> bill(@PathVariable String billId) {
        return ApiResponse.ok(tuitionService.getBill(billId));
    }

    @PostMapping("/bills/{billId}/cancel")
    @RequirePermission("fin:education:bill")
    public ApiResponse<Object> cancelBill(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String billId, @Valid @RequestBody(required = false) AcademicDtos.CancelRequest
                    request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.bill.cancel:" + billId, key, request,
                Map.class, () -> tuitionService.cancelBill(billId,
                        request == null ? null : request.reason())));
    }

    @PostMapping("/bills/{billId}/recalculate")
    @RequirePermission("fin:education:bill")
    public ApiResponse<Object> recalculate(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String billId) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.bill.recalculate:" + billId, key, null,
                Map.class, () -> tuitionService.recalculateBill(billId)));
    }

    @PostMapping("/bills/batch")
    @RequirePermission("fin:education:bill")
    public ApiResponse<Object> billBatch(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody BillBatchRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.bill-batch.create", key, request, Map.class,
                () -> tuitionService.createBillBatch(request)));
    }

    /**
     * 处理批次，入参依次为批次。
     *
     * @param batchNo 批次
     *
     * @return 批次
     */
    @GetMapping("/bill-batches/{batchNo}")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> billBatch(@PathVariable String batchNo) {
        return ApiResponse.ok(tuitionService.getBillBatch(batchNo));
    }

    // ---------------------------------------------------------------- 缴费

    @PostMapping("/payments")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> createPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PaymentRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.payment.create", key, request, Map.class,
                () -> tuitionService.createPayment(request)));
    }

    @GetMapping("/payments")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> payments(@RequestParam(required = false) String billId,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(required = false) String page,
                                        @RequestParam(required = false) String size) {
        return ApiResponse.ok(tuitionService.listPayments(billId, status, page, size));
    }

    @PublicEndpoint
    @PostMapping("/payments/{paymentId}/notify")
    public ApiResponse<Object> notifyPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String paymentId, @Valid @RequestBody PaymentNotifyRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.payment.notify:" + paymentId, key, request,
                Map.class, () -> tuitionService.notifyPayment(paymentId, request)));
    }

    @PostMapping("/payments/batch-deduct")
    @RequirePermission("fin:education:bill")
    public ApiResponse<Object> batchDeduct(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody BatchDeductRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.payment.batch-deduct", key, request,
                Map.class, () -> tuitionService.batchDeduct(request)));
    }

    @PostMapping("/payments/batch-deduct/{batchNo}/retry")
    @RequirePermission("fin:education:bill")
    public ApiResponse<Object> retryBatchDeduct(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String batchNo) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.payment.batch-deduct.retry:" + batchNo, key,
                null, Map.class, () -> tuitionService.retryBatchDeduct(batchNo)));
    }

    @PostMapping("/payments/{paymentId}/reverse")
    @RequirePermission("fin:education:bill")
    public ApiResponse<Object> reversePayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String paymentId,
            @Valid @RequestBody(required = false) AcademicDtos.CancelRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.payment.reverse:" + paymentId, key, request,
                Map.class, () -> tuitionService.reversePayment(paymentId,
                        request == null ? null : request.reason())));
    }

    @PostMapping("/payments/{paymentId}/receipt")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> receipt(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String paymentId, @Valid @RequestBody(required = false) ReceiptRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.payment.receipt:" + paymentId, key, request,
                Map.class, () -> tuitionService.issueReceipt(paymentId, request)));
    }

    // ---------------------------------------------------------------- 退费

    /**
     * 处理报价，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 报价
     */
    @PostMapping("/refunds/quote")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> quoteRefund(@Valid @RequestBody RefundQuoteRequest request) {
        return ApiResponse.ok(tuitionService.quoteRefund(request));
    }

    @PostMapping("/refunds")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> createRefund(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RefundRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.refund.create", key, request, Map.class,
                () -> tuitionService.createRefund(request)));
    }

    @GetMapping("/refunds")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> refunds(@RequestParam(required = false) String billId,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String page,
                                      @RequestParam(required = false) String size) {
        return ApiResponse.ok(tuitionService.listRefunds(billId, status, page, size));
    }

    @PostMapping("/refunds/{refundId}/approve")
    @RequirePermission({"edu:tuition:refund:approve", "fin:education:refund"})
    public ApiResponse<Object> approveRefund(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String refundId, @Valid @RequestBody RefundApproveRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.refund.approve:" + refundId, key, request,
                Map.class, () -> tuitionService.approveRefund(refundId, request.decision(),
                        request.comment())));
    }

    @PostMapping("/refunds/{refundId}/confirm-paid")
    @RequirePermission("fin:education:refund")
    public ApiResponse<Object> confirmRefundPaid(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String refundId, @Valid @RequestBody RefundPaidRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.refund.pay:" + refundId, key, request,
                Map.class, () -> tuitionService.confirmRefundPaid(refundId, request.voucherNo(),
                        request.paidAt(), request.remark())));
    }

    @PostMapping("/refunds/{refundId}/retry")
    @RequirePermission("fin:education:refund")
    public ApiResponse<Object> retryRefund(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String refundId) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.refund.retry:" + refundId, key, null, Map.class,
                () -> tuitionService.retryRefund(refundId)));
    }

    // ---------------------------------------------------------------- 减免

    @PostMapping("/reductions")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> createReduction(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody ReductionRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.reduction.create", key, request, Map.class,
                () -> tuitionService.createReduction(request)));
    }

    @GetMapping("/reductions")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> reductions(@RequestParam(required = false) String studentId,
                                          @RequestParam(required = false) String term,
                                          @RequestParam(required = false) String page,
                                          @RequestParam(required = false) String size) {
        return ApiResponse.ok(tuitionService.listReductions(studentId, term, page, size));
    }

    @PostMapping("/reductions/{reductionId}/approve")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> approveReduction(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String reductionId, @Valid @RequestBody RefundApproveRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.reduction.approve:" + reductionId, key,
                request, Map.class, () -> tuitionService.approveReduction(reductionId,
                        request.decision(), request.comment())));
    }

    // ---------------------------------------------------------------- 欠费与票据

    @GetMapping("/arrears")
    @RequirePermission("fin:education:read")
    public ApiResponse<Object> arrears(@RequestParam(required = false) String term,
                                       @RequestParam(required = false) String campusId,
                                       @RequestParam(required = false) Integer minDaysOverdue,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(tuitionService.arrears(term, campusId, minDaysOverdue, page, size));
    }

    @PostMapping("/invoices")
    @RequirePermission("fin:education:write")
    public ApiResponse<Object> createInvoice(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody InvoiceRequest request) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.invoice.create", key, request, Map.class,
                () -> tuitionService.createInvoice(request)));
    }

    @PostMapping("/invoices/{invoiceId}/red-flush")
    @RequirePermission("fin:education:refund")
    public ApiResponse<Object> redFlush(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String invoiceId) {
        String key = EduSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("fin.invoice.red-flush:" + invoiceId, key, null,
                Map.class, () -> tuitionService.redFlushInvoice(invoiceId)));
    }

    private static Integer parseVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(ifMatch.trim().replace("\"", "").replace("W/", ""));
        } catch (NumberFormatException ex) {
            throw EduErrors.finParam("If-Match 必须为版本号");
        }
    }
}
