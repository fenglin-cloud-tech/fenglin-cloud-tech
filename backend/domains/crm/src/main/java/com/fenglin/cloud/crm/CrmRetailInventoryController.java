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
import com.fenglin.cloud.crm.CrmRetailDtos.Recon;
import com.fenglin.cloud.crm.CrmRetailDtos.ReconRequest;
import com.fenglin.cloud.crm.CrmRetailDtos.Stock;
import com.fenglin.cloud.crm.CrmRetailDtos.StockRequest;

/**
 * 门店库存与渠道库存对账接口。权限点：crm:inventory:read/write/reconcile。
 */
@Tag(name = "客户关系 · CrmRetailInventory")
@RestController
@RequestMapping({"/api/v1/crm/retail/inventory", "/api/crm/retail/inventory"})
public class CrmRetailInventoryController {

    private final CrmRetailInventoryService inventoryService;

    public CrmRetailInventoryController(CrmRetailInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @RequirePermission({"crm:inventory:read"})
    public ApiResponse<List<Stock>> stocks(@RequestParam(required = false) String storeId,
                                           @RequestParam(required = false) String skuCode) {
        return ApiResponse.ok(inventoryService.stocks(storeId, skuCode));
    }

    @PostMapping
    @RequirePermission({"crm:inventory:write"})
    public ApiResponse<Stock> upsert(@Valid @RequestBody StockRequest request) {
        return ApiResponse.ok(inventoryService.upsert(request));
    }

    @GetMapping("/{storeId}/{skuCode}")
    @RequirePermission({"crm:inventory:read"})
    public ApiResponse<Stock> stock(@PathVariable String storeId, @PathVariable String skuCode) {
        return ApiResponse.ok(inventoryService.stock(storeId, skuCode));
    }

    @GetMapping("/reconciliations")
    @RequirePermission({"crm:inventory:read"})
    public ApiResponse<List<Recon>> recons(@RequestParam(required = false) String storeId) {
        return ApiResponse.ok(inventoryService.recons(storeId));
    }

    @PostMapping("/reconcile")
    @RequirePermission({"crm:inventory:reconcile"})
    public ApiResponse<Recon> reconcile(@Valid @RequestBody ReconRequest request) {
        return ApiResponse.ok(inventoryService.reconcile(request));
    }

    @GetMapping("/reconciliations/{reconId}")
    @RequirePermission({"crm:inventory:read"})
    public ApiResponse<Recon> recon(@PathVariable String reconId) {
        return ApiResponse.ok(inventoryService.recon(reconId));
    }

    @PostMapping("/reconciliations/{reconId}/confirm")
    @RequirePermission({"crm:inventory:reconcile"})
    public ApiResponse<Recon> confirm(@PathVariable String reconId) {
        return ApiResponse.ok(inventoryService.confirm(reconId));
    }
}
