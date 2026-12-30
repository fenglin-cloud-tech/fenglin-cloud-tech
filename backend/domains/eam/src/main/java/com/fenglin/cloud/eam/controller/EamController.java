package com.fenglin.cloud.eam.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.fenglin.cloud.eam.dto.EamDtos.Accessory;
import com.fenglin.cloud.eam.dto.EamDtos.AccessoryRequest;
import com.fenglin.cloud.eam.dto.EamDtos.Asset;
import com.fenglin.cloud.eam.dto.EamDtos.AssetDetail;
import com.fenglin.cloud.eam.dto.EamDtos.AssetPage;
import com.fenglin.cloud.eam.dto.EamDtos.AssetSource;
import com.fenglin.cloud.eam.dto.EamDtos.BorrowRequest;
import com.fenglin.cloud.eam.dto.EamDtos.Category;
import com.fenglin.cloud.eam.dto.EamDtos.CategoryRequest;
import com.fenglin.cloud.eam.dto.EamDtos.CheckTaskRequest;
import com.fenglin.cloud.eam.dto.EamDtos.CreateAssetRequest;
import com.fenglin.cloud.eam.dto.EamDtos.CreatePlanRequest;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationDetailPage;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationPreview;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationRun;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationRunPage;
import com.fenglin.cloud.eam.dto.EamDtos.DepreciationRunRequest;
import com.fenglin.cloud.eam.dto.EamDtos.DifferenceRequest;
import com.fenglin.cloud.eam.dto.EamDtos.DifferenceResult;
import com.fenglin.cloud.eam.dto.EamDtos.DisposeRequest;
import com.fenglin.cloud.eam.dto.EamDtos.GiveBackRequest;
import com.fenglin.cloud.eam.dto.EamDtos.InventoryPlanDetail;
import com.fenglin.cloud.eam.dto.EamDtos.InventoryPlanPage;
import com.fenglin.cloud.eam.dto.EamDtos.InventoryTask;
import com.fenglin.cloud.eam.dto.EamDtos.IssueRequest;
import com.fenglin.cloud.eam.dto.EamDtos.Location;
import com.fenglin.cloud.eam.dto.EamDtos.LocationRequest;
import com.fenglin.cloud.eam.dto.EamDtos.MetaOptions;
import com.fenglin.cloud.eam.dto.EamDtos.Overview;
import com.fenglin.cloud.eam.dto.EamDtos.RepairRequest;
import com.fenglin.cloud.eam.dto.EamDtos.ReturnRequest;
import com.fenglin.cloud.eam.dto.EamDtos.TimelineEvent;
import com.fenglin.cloud.eam.dto.EamDtos.TransferRequest;
import com.fenglin.cloud.eam.dto.EamDtos.UpdateAssetRequest;
import com.fenglin.cloud.eam.service.EamAssetService;
import com.fenglin.cloud.eam.service.EamDepreciationService;
import com.fenglin.cloud.eam.service.EamInventoryService;
import com.fenglin.cloud.eam.service.EamOverviewService;

/**
 * 丰麟云资产·固定资产对外接口，契约见 ecosystem/contracts/openapi/eam.yaml。
 * 权限点：eam:read / eam:asset:write / eam:asset:dispose / eam:depreciation:run /
 * eam:inventory:write。
 */
@Tag(name = "设备资产 · Eam")
@RestController
@RequestMapping({"/api/v1/eam", "/api/eam"})
public class EamController {

    private final EamAssetService assetService;
    private final EamDepreciationService depreciationService;
    private final EamInventoryService inventoryService;
    private final EamOverviewService overviewService;

    public EamController(EamAssetService assetService,
                         EamDepreciationService depreciationService,
                         EamInventoryService inventoryService,
                         EamOverviewService overviewService) {
        this.assetService = assetService;
        this.depreciationService = depreciationService;
        this.inventoryService = inventoryService;
        this.overviewService = overviewService;
    }

    // ---------------------------------------------------------------- 总览

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    @GetMapping("/overview")
    @RequirePermission({"eam:read"})
    public ApiResponse<Overview> overview(@RequestParam(required = false) String period) {
        return ApiResponse.ok(overviewService.overview(period));
    }

    // ---------------------------------------------------------------- 分类与地点

    @GetMapping("/categories")
    @RequirePermission({"eam:read"})
    public ApiResponse<List<Category>> categories(@RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String status) {
        return ApiResponse.ok(assetService.categories(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/categories")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Category> createCategory(@Valid @RequestBody CategoryRequest request) {
        return ApiResponse.ok(assetService.createCategory(request));
    }

    @PutMapping("/categories/{categoryId}")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Category> updateCategory(@PathVariable String categoryId,
                                                @Valid @RequestBody CategoryRequest request) {
        return ApiResponse.ok(assetService.updateCategory(categoryId, request));
    }

    /**
     * 处理相关数据，入参依次为检索关键字。
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    @GetMapping("/locations")
    @RequirePermission({"eam:read"})
    public ApiResponse<List<Location>> locations(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(assetService.locations(keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/locations")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Location> createLocation(@Valid @RequestBody LocationRequest request) {
        return ApiResponse.ok(assetService.createLocation(request));
    }

    @PutMapping("/locations/{locationId}")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Location> updateLocation(@PathVariable String locationId,
                                                @Valid @RequestBody LocationRequest request) {
        return ApiResponse.ok(assetService.updateLocation(locationId, request));
    }

    @GetMapping("/sources")
    @RequirePermission({"eam:read"})
    public ApiResponse<List<AssetSource>> sources() {
        return ApiResponse.ok(assetService.sources());
    }

    // ---------------------------------------------------------------- 资产卡片

    @GetMapping("/assets")
    @RequirePermission({"eam:read"})
    public ApiResponse<AssetPage> assets(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String categoryId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String departmentId,
                                         @RequestParam(required = false) String locationId,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(assetService.assets(keyword, categoryId, status, departmentId,
                locationId, page, size));
    }

    /**
     * 处理相关数据，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/assets/{assetId}")
    @RequirePermission({"eam:read"})
    public ApiResponse<AssetDetail> asset(@PathVariable String assetId) {
        return ApiResponse.ok(assetService.detail(assetId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/assets")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> createAsset(@Valid @RequestBody CreateAssetRequest request) {
        return ApiResponse.ok(assetService.create(request));
    }

    @PutMapping("/assets/{assetId}")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> updateAsset(@PathVariable String assetId,
                                          @Valid @RequestBody UpdateAssetRequest request) {
        return ApiResponse.ok(assetService.update(assetId, request));
    }

    /**
     * 处理相关数据，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/assets/{assetId}/timeline")
    @RequirePermission({"eam:read"})
    public ApiResponse<List<TimelineEvent>> timeline(@PathVariable String assetId) {
        return ApiResponse.ok(assetService.timeline(assetId));
    }

    // ---------------------------------------------------------------- 生命周期

    @PostMapping("/assets/{assetId}/issue")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> issue(@PathVariable String assetId,
                                    @Valid @RequestBody(required = false) IssueRequest request) {
        return ApiResponse.ok(assetService.issue(assetId, orDefault(request, new IssueRequest(
                null, null, null, null, null, null, null))));
    }

    @PostMapping("/assets/{assetId}/return")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> returnAsset(@PathVariable String assetId,
                                          @Valid @RequestBody(required = false) ReturnRequest request) {
        return ApiResponse.ok(assetService.returnAsset(assetId, orDefault(request,
                new ReturnRequest(null, null, null))));
    }

    @PostMapping("/assets/{assetId}/transfer")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> transfer(@PathVariable String assetId,
                                       @Valid @RequestBody TransferRequest request) {
        return ApiResponse.ok(assetService.transfer(assetId, request));
    }

    @PostMapping("/assets/{assetId}/borrow")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> borrow(@PathVariable String assetId,
                                     @Valid @RequestBody BorrowRequest request) {
        return ApiResponse.ok(assetService.borrow(assetId, request));
    }

    @PostMapping("/assets/{assetId}/give-back")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> giveBack(@PathVariable String assetId,
                                       @Valid @RequestBody(required = false) GiveBackRequest request) {
        return ApiResponse.ok(assetService.giveBack(assetId, orDefault(request,
                new GiveBackRequest(null, null))));
    }

    @PostMapping("/assets/{assetId}/repair")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Asset> repair(@PathVariable String assetId,
                                     @Valid @RequestBody RepairRequest request) {
        return ApiResponse.ok(assetService.repair(assetId, request));
    }

    @PostMapping("/assets/{assetId}/dispose")
    @RequirePermission({"eam:asset:dispose"})
    public ApiResponse<Asset> dispose(@PathVariable String assetId,
                                      @Valid @RequestBody DisposeRequest request) {
        return ApiResponse.ok(assetService.dispose(assetId, request));
    }

    // ---------------------------------------------------------------- 附属设备

    /**
     * 处理相关数据，入参依次为assetId 入参。
     *
     * @param assetId assetId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/assets/{assetId}/accessories")
    @RequirePermission({"eam:read"})
    public ApiResponse<List<Accessory>> accessories(@PathVariable String assetId) {
        return ApiResponse.ok(assetService.accessories(assetId));
    }

    @PostMapping("/assets/{assetId}/accessories")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Accessory> addAccessory(@PathVariable String assetId,
                                               @Valid @RequestBody AccessoryRequest request) {
        return ApiResponse.ok(assetService.addAccessory(assetId, request));
    }

    @PutMapping("/assets/{assetId}/accessories/{accessoryId}")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<Accessory> updateAccessory(@PathVariable String assetId,
                                                  @PathVariable String accessoryId,
                                                  @Valid @RequestBody AccessoryRequest request) {
        return ApiResponse.ok(assetService.updateAccessory(assetId, accessoryId, request));
    }

    @DeleteMapping("/assets/{assetId}/accessories/{accessoryId}")
    @RequirePermission({"eam:asset:write"})
    public ApiResponse<String> deleteAccessory(@PathVariable String assetId,
                                               @PathVariable String accessoryId) {
        assetService.deleteAccessory(assetId, accessoryId);
        return ApiResponse.ok(accessoryId);
    }

    // ---------------------------------------------------------------- 折旧

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    @GetMapping("/depreciation/preview")
    @RequirePermission({"eam:read"})
    public ApiResponse<DepreciationPreview> preview(@RequestParam String period) {
        return ApiResponse.ok(depreciationService.preview(period));
    }

    /**
     * 执行相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/depreciation/runs")
    @RequirePermission({"eam:depreciation:run"})
    public ApiResponse<DepreciationRun> run(@Valid @RequestBody DepreciationRunRequest request) {
        return ApiResponse.ok(depreciationService.run(request));
    }

    @GetMapping("/depreciation/runs")
    @RequirePermission({"eam:read"})
    public ApiResponse<DepreciationRunPage> runs(@RequestParam(required = false) String period,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(depreciationService.runs(period, page, size));
    }

    /**
     * 执行明细，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 明细
     */
    @GetMapping("/depreciation/runs/{runId}")
    @RequirePermission({"eam:read"})
    public ApiResponse<DepreciationRun> runDetail(@PathVariable String runId) {
        return ApiResponse.ok(depreciationService.runDetail(runId));
    }

    @GetMapping("/depreciation/details")
    @RequirePermission({"eam:read"})
    public ApiResponse<DepreciationDetailPage> details(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String assetId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(depreciationService.details(period, assetId, page, size));
    }

    // ---------------------------------------------------------------- 盘点

    @GetMapping("/inventory/plans")
    @RequirePermission({"eam:read"})
    public ApiResponse<InventoryPlanPage> plans(@RequestParam(required = false) String status,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        return ApiResponse.ok(inventoryService.plans(status, keyword, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/inventory/plans")
    @RequirePermission({"eam:inventory:write"})
    public ApiResponse<InventoryPlanDetail> createPlan(@Valid @RequestBody CreatePlanRequest request) {
        return ApiResponse.ok(inventoryService.createPlan(request));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/inventory/plans/{planId}")
    @RequirePermission({"eam:read"})
    public ApiResponse<InventoryPlanDetail> plan(@PathVariable String planId) {
        return ApiResponse.ok(inventoryService.detail(planId));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/inventory/plans/{planId}/tasks")
    @RequirePermission({"eam:read"})
    public ApiResponse<List<InventoryTask>> planTasks(@PathVariable String planId) {
        return ApiResponse.ok(inventoryService.detail(planId).tasks());
    }

    /**
     * 启动相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/inventory/plans/{planId}/start")
    @RequirePermission({"eam:inventory:write"})
    public ApiResponse<InventoryPlanDetail> startPlan(@PathVariable String planId) {
        return ApiResponse.ok(inventoryService.start(planId));
    }

    /**
     * 关闭相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/inventory/plans/{planId}/close")
    @RequirePermission({"eam:inventory:write"})
    public ApiResponse<InventoryPlanDetail> closePlan(@PathVariable String planId) {
        return ApiResponse.ok(inventoryService.close(planId));
    }

    @PostMapping("/inventory/tasks/{taskId}/check")
    @RequirePermission({"eam:inventory:write"})
    public ApiResponse<InventoryTask> checkTask(@PathVariable String taskId,
                                                @Valid @RequestBody CheckTaskRequest request) {
        return ApiResponse.ok(inventoryService.check(taskId, request));
    }

    @PostMapping("/inventory/plans/{planId}/surplus")
    @RequirePermission({"eam:inventory:write"})
    public ApiResponse<InventoryTask> registerSurplus(@PathVariable String planId,
                                                      @Valid @RequestBody CheckTaskRequest request) {
        return ApiResponse.ok(inventoryService.registerSurplus(planId, request));
    }

    @PostMapping("/inventory/plans/{planId}/differences")
    @RequirePermission({"eam:inventory:write"})
    public ApiResponse<DifferenceResult> handleDifferences(@PathVariable String planId,
                                                           @Valid @RequestBody DifferenceRequest request) {
        return ApiResponse.ok(inventoryService.handleDifferences(planId, request));
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/meta/options")
    @RequirePermission({"eam:read"})
    public ApiResponse<MetaOptions> metaOptions() {
        return ApiResponse.ok(assetService.metaOptions());
    }

    private static <T> T orDefault(T value, T fallback) {
        return value == null ? fallback : value;
    }
}
