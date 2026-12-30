package com.fenglin.cloud.cln.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.cln.dto.ClnDtos.DispenseRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.DispenseResult;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultPage;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultView;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderBatchRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderBatchResult;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderExecuteRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderPage;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderReasonRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.OrderView;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsReportPage;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsReportView;
import com.fenglin.cloud.cln.dto.ClnDtos.PrescriptionView;
import com.fenglin.cloud.cln.service.ClnIdempotency;
import com.fenglin.cloud.cln.service.ClnSupport;
import com.fenglin.cloud.cln.service.OrderService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 医嘱与处方接口（/api/cln/orders、/api/cln/prescriptions）。
 */
@Tag(name = "连锁医疗 · ClnOrder")
@RestController
@RequestMapping({"/api/v1/cln", "/api/cln"})
public class ClnOrderController {

    private final OrderService orderService;
    private final ClnIdempotency idempotency;

    public ClnOrderController(OrderService orderService, ClnIdempotency idempotency) {
        this.orderService = orderService;
        this.idempotency = idempotency;
    }

    @PostMapping("/orders")
    @RequirePermission("cln:order:write")
    public ApiResponse<OrderBatchResult> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OrderBatchRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("order.create", key, request,
                OrderBatchResult.class, () -> orderService.create(request)));
    }

    @GetMapping("/orders")
    @RequirePermission("cln:order:read")
    public ApiResponse<OrderPage> list(@RequestParam(required = false) String visitId,
                                       @RequestParam(required = false) String patientId,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String from,
                                       @RequestParam(required = false) String to,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(orderService.list(visitId, patientId, status, from, to, page, size));
    }

    @GetMapping("/visits/{visitId}/orders")
    @RequirePermission("cln:order:read")
    public ApiResponse<List<OrderView>> visitOrders(@PathVariable String visitId,
                                                             @RequestParam(required = false)
                                                             String status) {
        return ApiResponse.ok(orderService.listByVisit(visitId, status));
    }

    @PostMapping("/orders/{orderId}/submit")
    @RequirePermission("cln:order:submit")
    public ApiResponse<OrderView> submit(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String orderId) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("order.submit", key,
                Map.of("orderId", orderId), OrderView.class,
                () -> orderService.submit(orderId)));
    }

    @PostMapping("/orders/{orderId}/execute")
    @RequirePermission("cln:order:execute")
    public ApiResponse<OrderView> execute(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String orderId, @Valid @RequestBody(required = false) OrderExecuteRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("order.execute", key, request, OrderView.class,
                () -> orderService.execute(orderId, request)));
    }

    @PostMapping("/orders/{orderId}/stop")
    @RequirePermission("cln:order:write")
    public ApiResponse<OrderView> stop(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String orderId, @Valid @RequestBody OrderReasonRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("order.stop", key, request, OrderView.class,
                () -> orderService.stop(orderId, request == null ? null : request.reason())));
    }

    @PostMapping("/orders/{orderId}/cancel")
    @RequirePermission("cln:order:write")
    public ApiResponse<OrderView> cancel(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String orderId, @Valid @RequestBody OrderReasonRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("order.cancel", key, request, OrderView.class,
                () -> orderService.cancel(orderId, request == null ? null : request.reason())));
    }

    /**
     * 处理相关数据，入参依次为prescriptionId 入参。
     *
     * @param prescriptionId prescriptionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/prescriptions/{prescriptionId}")
    @RequirePermission("cln:prescription:read")
    public ApiResponse<PrescriptionView> prescription(@PathVariable String prescriptionId) {
        return ApiResponse.ok(orderService.prescription(prescriptionId));
    }

    @PostMapping("/prescriptions/{prescriptionId}/verify")
    @RequirePermission("cln:prescription:verify")
    public ApiResponse<PrescriptionView> verify(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String prescriptionId) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("prescription.verify", key,
                Map.of("prescriptionId", prescriptionId), PrescriptionView.class,
                () -> orderService.verify(prescriptionId)));
    }

    @PostMapping("/prescriptions/{prescriptionId}/reject")
    @RequirePermission("cln:prescription:verify")
    public ApiResponse<PrescriptionView> reject(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String prescriptionId, @Valid @RequestBody OrderReasonRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("prescription.reject", key, request,
                PrescriptionView.class,
                () -> orderService.reject(prescriptionId,
                        request == null ? null : request.reason())));
    }

    @PostMapping("/prescriptions/{prescriptionId}/dispense")
    @RequirePermission("cln:prescription:dispense")
    public ApiResponse<DispenseResult> dispense(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String prescriptionId, @Valid @RequestBody DispenseRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("prescription.dispense", key, request,
                DispenseResult.class, () -> orderService.dispense(prescriptionId, request)));
    }

    // ---------------------------------------------------------------- LIS / PACS 结果读取

    @GetMapping("/lis/results")
    @RequirePermission("cln:lis:read")
    public ApiResponse<LisResultPage> lisResults(@RequestParam(required = false) String patientId,
                                                 @RequestParam(required = false) String visitId,
                                                 @RequestParam(required = false)
                                                 String abnormalOnly,
                                                 @RequestParam(required = false) String from,
                                                 @RequestParam(required = false) String to,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(orderService.lisResults(patientId, visitId, abnormalOnly, from, to,
                page, size));
    }

    /**
     * 处理相关数据，入参依次为resultId 入参。
     *
     * @param resultId resultId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/lis/results/{resultId}")
    @RequirePermission("cln:lis:read")
    public ApiResponse<LisResultView> lisResult(@PathVariable String resultId) {
        return ApiResponse.ok(orderService.lisResult(resultId));
    }

    @GetMapping("/pacs/reports")
    @RequirePermission("cln:pacs:read")
    public ApiResponse<PacsReportPage> pacsReports(@RequestParam(required = false) String patientId,
                                                   @RequestParam(required = false) String visitId,
                                                   @RequestParam(required = false) String from,
                                                   @RequestParam(required = false) String to,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(orderService.pacsReports(patientId, visitId, from, to, page, size));
    }

    /**
     * 处理相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/pacs/reports/{reportId}")
    @RequirePermission("cln:pacs:read")
    public ApiResponse<PacsReportView> pacsReport(@PathVariable String reportId) {
        return ApiResponse.ok(orderService.pacsReport(reportId));
    }
}
