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
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Recon;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ReconRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Stock;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.StockRequest;
import com.fenglin.cloud.crm.service.CrmRetailInventoryService;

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

    /**
     * 保存相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping
    @RequirePermission({"crm:inventory:write"})
    public ApiResponse<Stock> upsert(@Valid @RequestBody StockRequest request) {
        return ApiResponse.ok(inventoryService.upsert(request));
    }

    /**
     * 处理相关数据，入参依次为存储、编码。
     *
     * @param storeId 存储
     *
     * @param skuCode 编码
     *
     * @return 相关数据
     */
    @GetMapping("/{storeId}/{skuCode}")
    @RequirePermission({"crm:inventory:read"})
    public ApiResponse<Stock> stock(@PathVariable String storeId, @PathVariable String skuCode) {
        return ApiResponse.ok(inventoryService.stock(storeId, skuCode));
    }

    /**
     * 处理相关数据，入参依次为存储。
     *
     * @param storeId 存储
     *
     * @return 相关数据
     */
    @GetMapping("/reconciliations")
    @RequirePermission({"crm:inventory:read"})
    public ApiResponse<List<Recon>> recons(@RequestParam(required = false) String storeId) {
        return ApiResponse.ok(inventoryService.recons(storeId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/reconcile")
    @RequirePermission({"crm:inventory:reconcile"})
    public ApiResponse<Recon> reconcile(@Valid @RequestBody ReconRequest request) {
        return ApiResponse.ok(inventoryService.reconcile(request));
    }

    /**
     * 处理相关数据，入参依次为reconId 入参。
     *
     * @param reconId reconId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/reconciliations/{reconId}")
    @RequirePermission({"crm:inventory:read"})
    public ApiResponse<Recon> recon(@PathVariable String reconId) {
        return ApiResponse.ok(inventoryService.recon(reconId));
    }

    /**
     * 确认相关数据，入参依次为reconId 入参。
     *
     * @param reconId reconId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/reconciliations/{reconId}/confirm")
    @RequirePermission({"crm:inventory:reconcile"})
    public ApiResponse<Recon> confirm(@PathVariable String reconId) {
        return ApiResponse.ok(inventoryService.confirm(reconId));
    }
}
