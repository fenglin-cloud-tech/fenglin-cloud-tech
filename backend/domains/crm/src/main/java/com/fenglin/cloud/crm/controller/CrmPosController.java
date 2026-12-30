package com.fenglin.cloud.crm.controller;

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
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Dayclose;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.DaycloseRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosOrder;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosOrderPage;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosOrderRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosPaymentInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.PosRefundRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Register;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.RegisterRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Shift;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ShiftCloseRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ShiftRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Store;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.StoreRequest;
import com.fenglin.cloud.crm.service.CrmRetailPosService;

/**
 * 零售 POS 对外接口：门店与收银台、班次交班、POS 收银、支付、退款与日结。
 * 权限点：crm:retail:read/write、crm:pos:read/write/checkout/refund/shift/dayclose。
 */
@Tag(name = "客户关系 · CrmPos")
@RestController
@RequestMapping({"/api/v1/crm", "/api/crm"})
public class CrmPosController {

    private final CrmRetailPosService posService;

    public CrmPosController(CrmRetailPosService posService) {
        this.posService = posService;
    }

    // ---------------------------------------------------------------- 门店与收银台

    @GetMapping("/retail/stores")
    @RequirePermission({"crm:retail:read"})
    public ApiResponse<List<Store>> stores(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status) {
        return ApiResponse.ok(posService.stores(keyword, status));
    }

    /**
     * 创建存储，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 存储
     */
    @PostMapping("/retail/stores")
    @RequirePermission({"crm:retail:write"})
    public ApiResponse<Store> createStore(@Valid @RequestBody StoreRequest request) {
        return ApiResponse.ok(posService.createStore(request));
    }

    /**
     * 处理存储，入参依次为存储。
     *
     * @param storeId 存储
     *
     * @return 存储
     */
    @GetMapping("/retail/stores/{storeId}")
    @RequirePermission({"crm:retail:read"})
    public ApiResponse<Store> store(@PathVariable String storeId) {
        return ApiResponse.ok(posService.store(storeId));
    }

    /**
     * 处理相关数据，入参依次为存储。
     *
     * @param storeId 存储
     *
     * @return 相关数据
     */
    @GetMapping("/retail/stores/{storeId}/registers")
    @RequirePermission({"crm:retail:read"})
    public ApiResponse<List<Register>> registers(@PathVariable String storeId) {
        return ApiResponse.ok(posService.registers(storeId));
    }

    @PostMapping("/retail/stores/{storeId}/registers")
    @RequirePermission({"crm:retail:write"})
    public ApiResponse<Register> createRegister(@PathVariable String storeId,
                                                @Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(posService.createRegister(storeId, request));
    }

    // ---------------------------------------------------------------- 班次与日结

    @GetMapping("/retail/shifts")
    @RequirePermission({"crm:retail:read"})
    public ApiResponse<List<Shift>> shifts(@RequestParam(required = false) String storeId,
                                           @RequestParam(required = false) String status) {
        return ApiResponse.ok(posService.shifts(storeId, status));
    }

    /**
     * 开启相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/retail/shifts")
    @RequirePermission({"crm:retail:write"})
    public ApiResponse<Shift> openShift(@Valid @RequestBody ShiftRequest request) {
        return ApiResponse.ok(posService.openShift(request));
    }

    /**
     * 关闭相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/pos/shifts/close")
    @RequirePermission({"crm:pos:shift"})
    public ApiResponse<Shift> closeShift(@Valid @RequestBody ShiftCloseRequest request) {
        return ApiResponse.ok(posService.closeShift(request));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/pos/dayclose")
    @RequirePermission({"crm:pos:dayclose"})
    public ApiResponse<Dayclose> dayclose(@Valid @RequestBody DaycloseRequest request) {
        return ApiResponse.ok(posService.dayclose(request));
    }

    // ---------------------------------------------------------------- POS 收银

    @GetMapping("/pos/orders")
    @RequirePermission({"crm:pos:read"})
    public ApiResponse<PosOrderPage> orders(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String storeId,
                                            @RequestParam(required = false) String page,
                                            @RequestParam(required = false) String size) {
        return ApiResponse.ok(posService.orders(keyword, status, storeId, page, size));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/pos/orders")
    @RequirePermission({"crm:pos:write"})
    public ApiResponse<PosOrder> createOrder(@Valid @RequestBody PosOrderRequest request) {
        return ApiResponse.ok(posService.createOrder(request));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/pos/orders/{orderId}")
    @RequirePermission({"crm:pos:read"})
    public ApiResponse<PosOrder> order(@PathVariable String orderId) {
        return ApiResponse.ok(posService.order(orderId));
    }

    @PostMapping("/pos/orders/{orderId}/checkout")
    @RequirePermission({"crm:pos:checkout"})
    public ApiResponse<PosOrder> checkout(@PathVariable String orderId,
                                          @Valid @RequestBody(required = false)
                                          List<PosPaymentInput> payments) {
        return ApiResponse.ok(posService.checkout(orderId, payments));
    }

    @PostMapping("/pos/orders/{orderId}/refunds")
    @RequirePermission({"crm:pos:refund"})
    public ApiResponse<PosOrder> refund(@PathVariable String orderId,
                                        @Valid @RequestBody PosRefundRequest request) {
        return ApiResponse.ok(posService.refund(orderId, request));
    }
}
