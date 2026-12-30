package com.fenglin.cloud.scm.controller;

import java.util.List;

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
import com.fenglin.cloud.scm.dto.ScmDtos;
import com.fenglin.cloud.scm.dto.ScmDtos.CountRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Evaluation;
import com.fenglin.cloud.scm.dto.ScmDtos.EvaluationRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.GoodsReceipt;
import com.fenglin.cloud.scm.dto.ScmDtos.IssueRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Location;
import com.fenglin.cloud.scm.dto.ScmDtos.LocationRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Material;
import com.fenglin.cloud.scm.dto.ScmDtos.MaterialRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.PriceRecord;
import com.fenglin.cloud.scm.dto.ScmDtos.PurchaseOrder;
import com.fenglin.cloud.scm.dto.ScmDtos.PurchaseOrderPage;
import com.fenglin.cloud.scm.dto.ScmDtos.PurchaseOrderRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Qualification;
import com.fenglin.cloud.scm.dto.ScmDtos.QualificationRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Quote;
import com.fenglin.cloud.scm.dto.ScmDtos.QuoteRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.ReceiptPage;
import com.fenglin.cloud.scm.dto.ScmDtos.ReceiptRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Requisition;
import com.fenglin.cloud.scm.dto.ScmDtos.RequisitionPage;
import com.fenglin.cloud.scm.dto.ScmDtos.RequisitionRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Reservation;
import com.fenglin.cloud.scm.dto.ScmDtos.ReserveRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Rfq;
import com.fenglin.cloud.scm.dto.ScmDtos.RfqDetail;
import com.fenglin.cloud.scm.dto.ScmDtos.RfqPage;
import com.fenglin.cloud.scm.dto.ScmDtos.RfqRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.ScmActionRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.StockAlert;
import com.fenglin.cloud.scm.dto.ScmDtos.StockMovement;
import com.fenglin.cloud.scm.dto.ScmDtos.StockPage;
import com.fenglin.cloud.scm.dto.ScmDtos.Stocktake;
import com.fenglin.cloud.scm.dto.ScmDtos.StocktakePage;
import com.fenglin.cloud.scm.dto.ScmDtos.StocktakeRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Supplier;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierCategory;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierCategoryRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierDetail;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierPage;
import com.fenglin.cloud.scm.dto.ScmDtos.SupplierRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.TransferRequest;
import com.fenglin.cloud.scm.dto.ScmDtos.Warehouse;
import com.fenglin.cloud.scm.dto.ScmDtos.WarehouseRequest;
import com.fenglin.cloud.scm.service.ScmInventoryService;
import com.fenglin.cloud.scm.service.ScmPurchaseService;
import com.fenglin.cloud.scm.service.ScmSupplierService;

/**
 * 丰麟云供应链对外接口，契约见 ecosystem/contracts/openapi/scm.yaml。
 * 权限点：scm:supplier:read/write/approve、scm:purchase:read/write/approve、
 * scm:inventory:read/write/adjust。
 */
@Tag(name = "供应链 · Scm")
@RestController
@RequestMapping({"/api/v1/scm", "/api/scm"})
public class ScmController {

    private final ScmSupplierService supplierService;
    private final ScmPurchaseService purchaseService;
    private final ScmInventoryService inventoryService;

    public ScmController(ScmSupplierService supplierService, ScmPurchaseService purchaseService,
                         ScmInventoryService inventoryService) {
        this.supplierService = supplierService;
        this.purchaseService = purchaseService;
        this.inventoryService = inventoryService;
    }

    // ---------------------------------------------------------------- 供应商管理

    @GetMapping("/supplier-categories")
    @RequirePermission({"scm:supplier:read"})
    public ApiResponse<List<SupplierCategory>> supplierCategories(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(supplierService.categories(keyword, status));
    }

    @PostMapping("/supplier-categories")
    @RequirePermission({"scm:supplier:write"})
    public ApiResponse<SupplierCategory> createSupplierCategory(
            @Valid @RequestBody SupplierCategoryRequest request) {
        return ApiResponse.ok(supplierService.createCategory(request));
    }

    @GetMapping("/suppliers")
    @RequirePermission({"scm:supplier:read"})
    public ApiResponse<SupplierPage> suppliers(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String categoryId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String level,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(supplierService.suppliers(keyword, categoryId, status, level, page,
                size));
    }

    /**
     * 处理供应商，入参依次为供应商标识。
     *
     * @param supplierId 供应商标识
     *
     * @return 供应商
     */
    @GetMapping("/suppliers/{supplierId}")
    @RequirePermission({"scm:supplier:read"})
    public ApiResponse<SupplierDetail> supplier(@PathVariable String supplierId) {
        return ApiResponse.ok(supplierService.detail(supplierId));
    }

    /**
     * 创建供应商，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 供应商
     */
    @PostMapping("/suppliers")
    @RequirePermission({"scm:supplier:write"})
    public ApiResponse<Supplier> createSupplier(@Valid @RequestBody SupplierRequest request) {
        return ApiResponse.ok(supplierService.create(request));
    }

    @PutMapping("/suppliers/{supplierId}")
    @RequirePermission({"scm:supplier:write"})
    public ApiResponse<Supplier> updateSupplier(@PathVariable String supplierId,
                                                @Valid @RequestBody SupplierRequest request) {
        return ApiResponse.ok(supplierService.update(supplierId, request));
    }

    @PostMapping("/suppliers/{supplierId}/submit")
    @RequirePermission({"scm:supplier:write"})
    public ApiResponse<Supplier> submitSupplier(@PathVariable String supplierId,
                                                @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(supplierService.submit(supplierId, request));
    }

    @PostMapping("/suppliers/{supplierId}/approve")
    @RequirePermission({"scm:supplier:approve"})
    public ApiResponse<Supplier> approveSupplier(@PathVariable String supplierId,
                                                 @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(supplierService.approve(supplierId, request));
    }

    @PostMapping("/suppliers/{supplierId}/reject")
    @RequirePermission({"scm:supplier:approve"})
    public ApiResponse<Supplier> rejectSupplier(@PathVariable String supplierId,
                                                @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(supplierService.reject(supplierId, request));
    }

    @PostMapping("/suppliers/{supplierId}/freeze")
    @RequirePermission({"scm:supplier:approve"})
    public ApiResponse<Supplier> freezeSupplier(@PathVariable String supplierId,
                                                @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(supplierService.freeze(supplierId, request));
    }

    @PostMapping("/suppliers/{supplierId}/unfreeze")
    @RequirePermission({"scm:supplier:approve"})
    public ApiResponse<Supplier> unfreezeSupplier(@PathVariable String supplierId,
                                                  @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(supplierService.unfreeze(supplierId, request));
    }

    @PostMapping("/suppliers/{supplierId}/blacklist")
    @RequirePermission({"scm:supplier:approve"})
    public ApiResponse<Supplier> blacklistSupplier(@PathVariable String supplierId,
                                                   @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(supplierService.blacklist(supplierId, request));
    }

    @PostMapping("/suppliers/{supplierId}/reinstate")
    @RequirePermission({"scm:supplier:approve"})
    public ApiResponse<Supplier> reinstateSupplier(@PathVariable String supplierId,
                                                   @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(supplierService.reinstate(supplierId, request));
    }

    /**
     * 处理相关数据，入参依次为供应商标识。
     *
     * @param supplierId 供应商标识
     *
     * @return 相关数据
     */
    @GetMapping("/suppliers/{supplierId}/qualifications")
    @RequirePermission({"scm:supplier:read"})
    public ApiResponse<List<Qualification>> qualifications(@PathVariable String supplierId) {
        return ApiResponse.ok(supplierService.qualifications(supplierId));
    }

    @PostMapping("/suppliers/{supplierId}/qualifications")
    @RequirePermission({"scm:supplier:write"})
    public ApiResponse<Qualification> addQualification(@PathVariable String supplierId,
                                                       @Valid @RequestBody QualificationRequest request) {
        return ApiResponse.ok(supplierService.addQualification(supplierId, request));
    }

    /**
     * 处理相关数据，入参依次为供应商标识。
     *
     * @param supplierId 供应商标识
     *
     * @return 相关数据
     */
    @GetMapping("/suppliers/{supplierId}/evaluations")
    @RequirePermission({"scm:supplier:read"})
    public ApiResponse<List<Evaluation>> evaluations(@PathVariable String supplierId) {
        return ApiResponse.ok(supplierService.evaluations(supplierId));
    }

    @PostMapping("/suppliers/{supplierId}/evaluations")
    @RequirePermission({"scm:supplier:write"})
    public ApiResponse<Evaluation> evaluate(@PathVariable String supplierId,
                                            @Valid @RequestBody EvaluationRequest request) {
        return ApiResponse.ok(supplierService.evaluate(supplierId, request));
    }

    // ---------------------------------------------------------------- 采购管理

    @GetMapping("/requisitions")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<RequisitionPage> requisitions(@RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String page,
                                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(purchaseService.requisitions(keyword, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为requisitionId 入参。
     *
     * @param requisitionId requisitionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/requisitions/{requisitionId}")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<Requisition> requisition(@PathVariable String requisitionId) {
        return ApiResponse.ok(purchaseService.requisition(requisitionId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/requisitions")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<Requisition> createRequisition(@Valid @RequestBody RequisitionRequest request) {
        return ApiResponse.ok(purchaseService.createRequisition(request));
    }

    @PutMapping("/requisitions/{requisitionId}")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<Requisition> updateRequisition(@PathVariable String requisitionId,
                                                      @Valid @RequestBody RequisitionRequest request) {
        return ApiResponse.ok(purchaseService.updateRequisition(requisitionId, request));
    }

    @PostMapping("/requisitions/{requisitionId}/submit")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<Requisition> submitRequisition(@PathVariable String requisitionId,
                                                      @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(purchaseService.submitRequisition(requisitionId, request));
    }

    @PostMapping("/requisitions/{requisitionId}/approve")
    @RequirePermission({"scm:purchase:approve"})
    public ApiResponse<Requisition> approveRequisition(@PathVariable String requisitionId,
                                                       @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(purchaseService.approveRequisition(requisitionId, request));
    }

    @PostMapping("/requisitions/{requisitionId}/reject")
    @RequirePermission({"scm:purchase:approve"})
    public ApiResponse<Requisition> rejectRequisition(@PathVariable String requisitionId,
                                                      @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(purchaseService.rejectRequisition(requisitionId, request));
    }

    @PostMapping("/requisitions/{requisitionId}/close")
    @RequirePermission({"scm:purchase:approve"})
    public ApiResponse<Requisition> closeRequisition(@PathVariable String requisitionId,
                                                     @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(purchaseService.closeRequisition(requisitionId, request));
    }

    @GetMapping("/rfqs")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<RfqPage> rfqs(@RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(required = false) String page,
                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(purchaseService.rfqs(keyword, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为rfqId 入参。
     *
     * @param rfqId rfqId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/rfqs/{rfqId}")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<RfqDetail> rfq(@PathVariable String rfqId) {
        return ApiResponse.ok(purchaseService.rfq(rfqId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/rfqs")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<Rfq> createRfq(@Valid @RequestBody RfqRequest request) {
        return ApiResponse.ok(purchaseService.createRfq(request));
    }

    @PostMapping("/rfqs/{rfqId}/quotes")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<Quote> addQuote(@PathVariable String rfqId,
                                       @Valid @RequestBody QuoteRequest request) {
        return ApiResponse.ok(purchaseService.addQuote(rfqId, request));
    }

    @PostMapping("/rfqs/{rfqId}/award")
    @RequirePermission({"scm:purchase:approve"})
    public ApiResponse<PurchaseOrder> award(@PathVariable String rfqId,
                                            @Valid @RequestBody ScmDtos.AwardRequest request) {
        return ApiResponse.ok(purchaseService.award(rfqId, request));
    }

    @GetMapping("/orders")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<PurchaseOrderPage> orders(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String supplierId,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(purchaseService.orders(keyword, status, supplierId, page, size));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/orders/{orderId}")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<PurchaseOrder> order(@PathVariable String orderId) {
        return ApiResponse.ok(purchaseService.order(orderId));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/orders")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<PurchaseOrder> createOrder(@Valid @RequestBody PurchaseOrderRequest request) {
        return ApiResponse.ok(purchaseService.createOrder(request));
    }

    @PostMapping("/orders/{orderId}/submit")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<PurchaseOrder> submitOrder(@PathVariable String orderId,
                                                  @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(purchaseService.submitOrder(orderId, request));
    }

    @PostMapping("/orders/{orderId}/approve")
    @RequirePermission({"scm:purchase:approve"})
    public ApiResponse<PurchaseOrder> approveOrder(@PathVariable String orderId,
                                                   @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(purchaseService.approveOrder(orderId, request));
    }

    @PostMapping("/orders/{orderId}/cancel")
    @RequirePermission({"scm:purchase:approve"})
    public ApiResponse<PurchaseOrder> cancelOrder(@PathVariable String orderId,
                                                  @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(purchaseService.cancelOrder(orderId, request));
    }

    @GetMapping("/receipts")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<ReceiptPage> receipts(@RequestParam(required = false) String orderId,
                                             @RequestParam(required = false) String type,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(purchaseService.receipts(orderId, type, page, size));
    }

    /**
     * 处理相关数据，入参依次为receiptId 入参。
     *
     * @param receiptId receiptId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/receipts/{receiptId}")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<GoodsReceipt> receipt(@PathVariable String receiptId) {
        return ApiResponse.ok(purchaseService.receipt(receiptId));
    }

    @PostMapping("/orders/{orderId}/receipts")
    @RequirePermission({"scm:purchase:write"})
    public ApiResponse<GoodsReceipt> createReceipt(@PathVariable String orderId,
                                                   @Valid @RequestBody ReceiptRequest request) {
        return ApiResponse.ok(purchaseService.createReceipt(orderId, request));
    }

    /**
     * 确认相关数据，入参依次为receiptId 入参。
     *
     * @param receiptId receiptId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/receipts/{receiptId}/confirm")
    @RequirePermission({"scm:purchase:approve"})
    public ApiResponse<GoodsReceipt> confirmReceipt(@PathVariable String receiptId) {
        return ApiResponse.ok(purchaseService.confirmReceipt(receiptId));
    }

    @GetMapping("/prices")
    @RequirePermission({"scm:purchase:read"})
    public ApiResponse<List<PriceRecord>> prices(@RequestParam(required = false) String materialId,
                                                 @RequestParam(required = false) String materialCode) {
        return ApiResponse.ok(purchaseService.prices(materialId, materialCode));
    }

    // ---------------------------------------------------------------- 库存与仓储

    @GetMapping("/warehouses")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<List<Warehouse>> warehouses(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String status) {
        return ApiResponse.ok(inventoryService.warehouses(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/warehouses")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Warehouse> createWarehouse(@Valid @RequestBody WarehouseRequest request) {
        return ApiResponse.ok(inventoryService.createWarehouse(request));
    }

    @PutMapping("/warehouses/{warehouseId}")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Warehouse> updateWarehouse(@PathVariable String warehouseId,
                                                  @Valid @RequestBody WarehouseRequest request) {
        return ApiResponse.ok(inventoryService.updateWarehouse(warehouseId, request));
    }

    /**
     * 处理相关数据，入参依次为仓库标识。
     *
     * @param warehouseId 仓库标识
     *
     * @return 相关数据
     */
    @GetMapping("/warehouses/{warehouseId}/locations")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<List<Location>> locations(@PathVariable String warehouseId) {
        return ApiResponse.ok(inventoryService.locations(warehouseId));
    }

    @PostMapping("/warehouses/{warehouseId}/locations")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Location> createLocation(@PathVariable String warehouseId,
                                                @Valid @RequestBody LocationRequest request) {
        return ApiResponse.ok(inventoryService.createLocation(warehouseId, request));
    }

    @PutMapping("/warehouses/{warehouseId}/locations/{locationId}")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Location> updateLocation(@PathVariable String warehouseId,
                                                @PathVariable String locationId,
                                                @Valid @RequestBody LocationRequest request) {
        return ApiResponse.ok(inventoryService.updateLocation(warehouseId, locationId, request));
    }

    @GetMapping("/materials")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<List<Material>> materials(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String category,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(inventoryService.materials(keyword, category, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/materials")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Material> createMaterial(@Valid @RequestBody MaterialRequest request) {
        return ApiResponse.ok(inventoryService.createMaterial(request));
    }

    @PutMapping("/materials/{materialId}")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Material> updateMaterial(@PathVariable String materialId,
                                                @Valid @RequestBody MaterialRequest request) {
        return ApiResponse.ok(inventoryService.updateMaterial(materialId, request));
    }

    @GetMapping("/stocks")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<StockPage> stocks(@RequestParam(required = false) String warehouseId,
                                         @RequestParam(required = false) String materialId,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(inventoryService.stocks(warehouseId, materialId, keyword, page, size));
    }

    @GetMapping("/stock-movements")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<List<StockMovement>> movements(
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String materialId,
            @RequestParam(required = false) String limit) {
        return ApiResponse.ok(inventoryService.movements(warehouseId, materialId, limit));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/stocks/issue")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<StockMovement> issue(@Valid @RequestBody IssueRequest request) {
        return ApiResponse.ok(inventoryService.issue(request));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/stocks/transfer")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<List<StockMovement>> transfer(@Valid @RequestBody TransferRequest request) {
        return ApiResponse.ok(inventoryService.transfer(request));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/stocks/reserve")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Reservation> reserve(@Valid @RequestBody ReserveRequest request) {
        return ApiResponse.ok(inventoryService.reserve(request));
    }

    @GetMapping("/reservations")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<List<Reservation>> reservations(
            @RequestParam(required = false) String materialId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(inventoryService.reservations(materialId, status));
    }

    @PostMapping("/reservations/{reservationId}/release")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Reservation> releaseReservation(@PathVariable String reservationId,
                                                       @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(inventoryService.releaseReservation(reservationId, request));
    }

    @GetMapping("/stocktakes")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<StocktakePage> stocktakes(@RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(inventoryService.stocktakes(status, keyword, page, size));
    }

    /**
     * 处理相关数据，入参依次为stocktakeId 入参。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/stocktakes/{stocktakeId}")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<Stocktake> stocktake(@PathVariable String stocktakeId) {
        return ApiResponse.ok(inventoryService.stocktake(stocktakeId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/stocktakes")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Stocktake> createStocktake(@Valid @RequestBody StocktakeRequest request) {
        return ApiResponse.ok(inventoryService.createStocktake(request));
    }

    /**
     * 启动相关数据，入参依次为stocktakeId 入参。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/stocktakes/{stocktakeId}/start")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Stocktake> startStocktake(@PathVariable String stocktakeId) {
        return ApiResponse.ok(inventoryService.startStocktake(stocktakeId));
    }

    @PostMapping("/stocktakes/{stocktakeId}/lines/{lineId}/count")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Stocktake> countStocktakeLine(@PathVariable String stocktakeId,
                                                     @PathVariable String lineId,
                                                     @Valid @RequestBody CountRequest request) {
        return ApiResponse.ok(inventoryService.countLine(stocktakeId, lineId, request));
    }

    /**
     * 处理相关数据，入参依次为stocktakeId 入参。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/stocktakes/{stocktakeId}/complete")
    @RequirePermission({"scm:inventory:write"})
    public ApiResponse<Stocktake> completeStocktake(@PathVariable String stocktakeId) {
        return ApiResponse.ok(inventoryService.completeStocktake(stocktakeId));
    }

    /**
     * 处理相关数据，入参依次为stocktakeId 入参。
     *
     * @param stocktakeId stocktakeId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/stocktakes/{stocktakeId}/adjust")
    @RequirePermission({"scm:inventory:adjust"})
    public ApiResponse<Stocktake> adjustStocktake(@PathVariable String stocktakeId) {
        return ApiResponse.ok(inventoryService.adjustStocktake(stocktakeId));
    }

    /**
     * 处理相关数据，入参依次为状态。
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    @GetMapping("/alerts")
    @RequirePermission({"scm:inventory:read"})
    public ApiResponse<List<StockAlert>> alerts(@RequestParam(required = false) String status) {
        return ApiResponse.ok(inventoryService.alerts(status));
    }
}
