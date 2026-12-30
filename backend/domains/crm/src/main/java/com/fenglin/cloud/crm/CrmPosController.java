package com.fenglin.cloud.crm;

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
import com.fenglin.cloud.crm.CrmRetailDtos.Dayclose;
import com.fenglin.cloud.crm.CrmRetailDtos.DaycloseRequest;
import com.fenglin.cloud.crm.CrmRetailDtos.PosOrder;
import com.fenglin.cloud.crm.CrmRetailDtos.PosOrderPage;
import com.fenglin.cloud.crm.CrmRetailDtos.PosOrderRequest;
import com.fenglin.cloud.crm.CrmRetailDtos.PosPaymentInput;
import com.fenglin.cloud.crm.CrmRetailDtos.PosRefundRequest;
import com.fenglin.cloud.crm.CrmRetailDtos.Register;
import com.fenglin.cloud.crm.CrmRetailDtos.RegisterRequest;
import com.fenglin.cloud.crm.CrmRetailDtos.Shift;
import com.fenglin.cloud.crm.CrmRetailDtos.ShiftCloseRequest;
import com.fenglin.cloud.crm.CrmRetailDtos.ShiftRequest;
import com.fenglin.cloud.crm.CrmRetailDtos.Store;
import com.fenglin.cloud.crm.CrmRetailDtos.StoreRequest;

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

    @PostMapping("/retail/stores")
    @RequirePermission({"crm:retail:write"})
    public ApiResponse<Store> createStore(@Valid @RequestBody StoreRequest request) {
        return ApiResponse.ok(posService.createStore(request));
    }

    @GetMapping("/retail/stores/{storeId}")
    @RequirePermission({"crm:retail:read"})
    public ApiResponse<Store> store(@PathVariable String storeId) {
        return ApiResponse.ok(posService.store(storeId));
    }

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

    @PostMapping("/retail/shifts")
    @RequirePermission({"crm:retail:write"})
    public ApiResponse<Shift> openShift(@Valid @RequestBody ShiftRequest request) {
        return ApiResponse.ok(posService.openShift(request));
    }

    @PostMapping("/pos/shifts/close")
    @RequirePermission({"crm:pos:shift"})
    public ApiResponse<Shift> closeShift(@Valid @RequestBody ShiftCloseRequest request) {
        return ApiResponse.ok(posService.closeShift(request));
    }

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

    @PostMapping("/pos/orders")
    @RequirePermission({"crm:pos:write"})
    public ApiResponse<PosOrder> createOrder(@Valid @RequestBody PosOrderRequest request) {
        return ApiResponse.ok(posService.createOrder(request));
    }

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
