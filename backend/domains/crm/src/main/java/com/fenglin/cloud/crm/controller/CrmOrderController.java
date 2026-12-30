package com.fenglin.cloud.crm.controller;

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
import com.fenglin.cloud.crm.dto.CrmDtos.CrmActionRequest;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.AllocationRequest;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.InvoiceRequest;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.Order;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.OrderPage;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.OrderRequest;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.PaymentRequest;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.ReceiveRequest;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.ReturnRequest;
import com.fenglin.cloud.crm.dto.CrmOrderDtos.ShipRequest;
import com.fenglin.cloud.crm.service.CrmOrderService;

/**
 * 订单与履约对外接口，契约见 ecosystem/contracts/openapi/crm.yaml。
 * 权限点：crm:order:read/write/confirm/ship。
 */
@Tag(name = "客户关系 · CrmOrder")
@RestController
@RequestMapping({"/api/v1/crm", "/api/crm"})
public class CrmOrderController {

    private final CrmOrderService orderService;

    public CrmOrderController(CrmOrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/orders")
    @RequirePermission({"crm:order:read"})
    public ApiResponse<OrderPage> orders(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String accountId,
                                         @RequestParam(required = false) String paymentStatus,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(orderService.orders(keyword, status, accountId, paymentStatus,
                page, size));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/orders")
    @RequirePermission({"crm:order:write"})
    public ApiResponse<Order> createOrder(@Valid @RequestBody OrderRequest request) {
        return ApiResponse.ok(orderService.create(request));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/orders/{orderId}")
    @RequirePermission({"crm:order:read"})
    public ApiResponse<Order> order(@PathVariable String orderId) {
        return ApiResponse.ok(orderService.detail(orderId));
    }

    @PutMapping("/orders/{orderId}")
    @RequirePermission({"crm:order:write"})
    public ApiResponse<Order> updateOrder(@PathVariable String orderId,
                                          @Valid @RequestBody OrderRequest request) {
        return ApiResponse.ok(orderService.update(orderId, request));
    }

    /**
     * 确认订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @PostMapping("/orders/{orderId}/confirm")
    @RequirePermission({"crm:order:confirm"})
    public ApiResponse<Order> confirmOrder(@PathVariable String orderId) {
        return ApiResponse.ok(orderService.confirm(orderId));
    }

    @PostMapping("/orders/{orderId}/allocate")
    @RequirePermission({"crm:order:write"})
    public ApiResponse<Order> allocateOrder(@PathVariable String orderId,
                                            @Valid @RequestBody AllocationRequest request) {
        return ApiResponse.ok(orderService.allocate(orderId, request));
    }

    @PostMapping("/orders/{orderId}/ship")
    @RequirePermission({"crm:order:ship"})
    public ApiResponse<Order> shipOrder(@PathVariable String orderId,
                                        @Valid @RequestBody(required = false) ShipRequest request) {
        return ApiResponse.ok(orderService.ship(orderId, request));
    }

    @PostMapping("/orders/{orderId}/receive")
    @RequirePermission({"crm:order:ship"})
    public ApiResponse<Order> receiveOrder(@PathVariable String orderId,
                                           @Valid @RequestBody(required = false) ReceiveRequest request) {
        return ApiResponse.ok(orderService.receive(orderId, request));
    }

    /**
     * 关闭订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @PostMapping("/orders/{orderId}/close")
    @RequirePermission({"crm:order:write"})
    public ApiResponse<Order> closeOrder(@PathVariable String orderId) {
        return ApiResponse.ok(orderService.close(orderId));
    }

    @PostMapping("/orders/{orderId}/cancel")
    @RequirePermission({"crm:order:write"})
    public ApiResponse<Order> cancelOrder(@PathVariable String orderId,
                                          @Valid @RequestBody CrmActionRequest request) {
        return ApiResponse.ok(orderService.cancel(orderId, request == null ? null : request.reason()));
    }

    @PostMapping("/orders/{orderId}/returns")
    @RequirePermission({"crm:order:ship"})
    public ApiResponse<Order> returnOrder(@PathVariable String orderId,
                                          @Valid @RequestBody ReturnRequest request) {
        return ApiResponse.ok(orderService.registerReturn(orderId, request));
    }

    @PostMapping("/orders/{orderId}/payments")
    @RequirePermission({"crm:order:write"})
    public ApiResponse<Order> registerPayment(@PathVariable String orderId,
                                              @Valid @RequestBody PaymentRequest request) {
        return ApiResponse.ok(orderService.registerPayment(orderId, request));
    }

    @PostMapping("/orders/{orderId}/invoices")
    @RequirePermission({"crm:order:write"})
    public ApiResponse<Order> linkInvoice(@PathVariable String orderId,
                                          @Valid @RequestBody InvoiceRequest request) {
        return ApiResponse.ok(orderService.linkInvoice(orderId, request));
    }
}
