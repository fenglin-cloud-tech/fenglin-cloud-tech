package com.fenglin.cloud.mom.controller;

import java.math.BigDecimal;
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
import com.fenglin.cloud.mom.dto.MomCostDtos.CostCollectRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostCollection;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRestoration;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRollupRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRun;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostRunRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostStandard;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostStandardRequest;
import com.fenglin.cloud.mom.dto.MomCostDtos.CostVarianceReport;
import com.fenglin.cloud.mom.dto.MomCostDtos.WipBalance;
import com.fenglin.cloud.mom.dto.MomDtos.AndonCall;
import com.fenglin.cloud.mom.dto.MomDtos.AndonCallRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Barcode;
import com.fenglin.cloud.mom.dto.MomDtos.BarcodeRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Bom;
import com.fenglin.cloud.mom.dto.MomDtos.BomLine;
import com.fenglin.cloud.mom.dto.MomDtos.BomRequest;
import com.fenglin.cloud.mom.dto.MomDtos.BomTree;
import com.fenglin.cloud.mom.dto.MomDtos.CalendarDay;
import com.fenglin.cloud.mom.dto.MomDtos.CalendarDayRequest;
import com.fenglin.cloud.mom.dto.MomDtos.CapacityLoad;
import com.fenglin.cloud.mom.dto.MomDtos.CapacityLoadRequest;
import com.fenglin.cloud.mom.dto.MomDtos.CheckPlan;
import com.fenglin.cloud.mom.dto.MomDtos.CheckPlanRequest;
import com.fenglin.cloud.mom.dto.MomDtos.CheckTask;
import com.fenglin.cloud.mom.dto.MomDtos.CheckTaskRequest;
import com.fenglin.cloud.mom.dto.MomDtos.CheckTaskResultRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Dispatch;
import com.fenglin.cloud.mom.dto.MomDtos.DispatchRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Ecn;
import com.fenglin.cloud.mom.dto.MomDtos.EcnRequest;
import com.fenglin.cloud.mom.dto.MomDtos.EightDReport;
import com.fenglin.cloud.mom.dto.MomDtos.EightDRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Equipment;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentDowntime;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentDowntimeRequest;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentOee;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentRequest;
import com.fenglin.cloud.mom.dto.MomDtos.ExecutionDashboard;
import com.fenglin.cloud.mom.dto.MomDtos.Inspection;
import com.fenglin.cloud.mom.dto.MomDtos.InspectionRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Inventory;
import com.fenglin.cloud.mom.dto.MomDtos.InventorySyncResult;
import com.fenglin.cloud.mom.dto.MomDtos.IotReading;
import com.fenglin.cloud.mom.dto.MomDtos.IotReadingRequest;
import com.fenglin.cloud.mom.dto.MomDtos.MaintenanceCompleteRequest;
import com.fenglin.cloud.mom.dto.MomDtos.MaintenanceOrder;
import com.fenglin.cloud.mom.dto.MomDtos.MaintenanceOrderRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Material;
import com.fenglin.cloud.mom.dto.MomDtos.MaterialRequest;
import com.fenglin.cloud.mom.dto.MomDtos.MomActionRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Mps;
import com.fenglin.cloud.mom.dto.MomDtos.MpsLineInput;
import com.fenglin.cloud.mom.dto.MomDtos.MpsRequest;
import com.fenglin.cloud.mom.dto.MomDtos.MrpRun;
import com.fenglin.cloud.mom.dto.MomDtos.MrpRunDetail;
import com.fenglin.cloud.mom.dto.MomDtos.MrpRunRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Ncr;
import com.fenglin.cloud.mom.dto.MomDtos.NcrActionRequest;
import com.fenglin.cloud.mom.dto.MomDtos.NcrRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Plant;
import com.fenglin.cloud.mom.dto.MomDtos.PlantRequest;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionOrder;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionOrderRequest;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionReport;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionReportRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Routing;
import com.fenglin.cloud.mom.dto.MomDtos.RoutingRequest;
import com.fenglin.cloud.mom.dto.MomDtos.SamplingPlan;
import com.fenglin.cloud.mom.dto.MomDtos.SamplingPlanRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Schedule;
import com.fenglin.cloud.mom.dto.MomDtos.ScheduleRequest;
import com.fenglin.cloud.mom.dto.MomDtos.ScheduleResult;
import com.fenglin.cloud.mom.dto.MomDtos.SparePartIssue;
import com.fenglin.cloud.mom.dto.MomDtos.SparePartIssueRequest;
import com.fenglin.cloud.mom.dto.MomDtos.SpcSample;
import com.fenglin.cloud.mom.dto.MomDtos.SpcSampleRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Team;
import com.fenglin.cloud.mom.dto.MomDtos.TeamRequest;
import com.fenglin.cloud.mom.dto.MomDtos.TraceabilityRecord;
import com.fenglin.cloud.mom.dto.MomDtos.Wip;
import com.fenglin.cloud.mom.dto.MomDtos.WorkCenter;
import com.fenglin.cloud.mom.dto.MomDtos.WorkCenterRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Workshop;
import com.fenglin.cloud.mom.dto.MomDtos.WorkshopRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Workstation;
import com.fenglin.cloud.mom.dto.MomDtos.WorkstationRequest;
import com.fenglin.cloud.mom.service.MomBomService;
import com.fenglin.cloud.mom.service.MomCapacityService;
import com.fenglin.cloud.mom.service.MomCostService;
import com.fenglin.cloud.mom.service.MomCostStandardService;
import com.fenglin.cloud.mom.service.MomEcnService;
import com.fenglin.cloud.mom.service.MomEquipmentService;
import com.fenglin.cloud.mom.service.MomExecutionService;
import com.fenglin.cloud.mom.service.MomMasterDataService;
import com.fenglin.cloud.mom.service.MomMrpService;
import com.fenglin.cloud.mom.service.MomPlanningService;
import com.fenglin.cloud.mom.service.MomQualityService;
import com.fenglin.cloud.mom.service.MomRoutingService;
import com.fenglin.cloud.mom.service.MomWorkOrderService;
import com.fenglin.cloud.mom.service.ScmSnapshotClient;

/**
 * 丰麟云制造对外接口，契约见 ecosystem/contracts/openapi/mom.yaml。
 * 权限点：mom:bom:read/write/release（工艺与 BOM，含主数据与 ECN）、
 * mom:plan:read/write/run（主生产计划、MRP、产能与 APS、工单）、
 * mom:execution:read/write/report（派工、报工、条码、WIP、安灯与看板）、
 * mom:quality:read/write/inspect（检验、NCR、8D、追溯与 SPC）、
 * mom:equipment:read/write/maintain（设备台账、点检保养、维修、备件、停机与 OEE）。
 */
@Tag(name = "制造执行 · Mom")
@RestController
@RequestMapping({"/api/v1/mom", "/api/mom"})
public class MomController {

    private final MomMasterDataService masterDataService;
    private final MomBomService bomService;
    private final MomRoutingService routingService;
    private final MomEcnService ecnService;
    private final MomPlanningService planningService;
    private final MomMrpService mrpService;
    private final MomCapacityService capacityService;
    private final MomWorkOrderService workOrderService;
    private final MomExecutionService executionService;
    private final MomQualityService qualityService;
    private final MomEquipmentService equipmentService;
    private final MomCostStandardService costStandardService;
    private final MomCostService costService;
    private final ScmSnapshotClient scmSnapshotClient;

    public MomController(MomMasterDataService masterDataService, MomBomService bomService,
                         MomRoutingService routingService, MomEcnService ecnService,
                         MomPlanningService planningService, MomMrpService mrpService,
                         MomCapacityService capacityService, MomWorkOrderService workOrderService,
                         MomExecutionService executionService, MomQualityService qualityService,
                         MomEquipmentService equipmentService,
                         MomCostStandardService costStandardService, MomCostService costService,
                         ScmSnapshotClient scmSnapshotClient) {
        this.masterDataService = masterDataService;
        this.bomService = bomService;
        this.routingService = routingService;
        this.ecnService = ecnService;
        this.planningService = planningService;
        this.mrpService = mrpService;
        this.capacityService = capacityService;
        this.workOrderService = workOrderService;
        this.executionService = executionService;
        this.qualityService = qualityService;
        this.equipmentService = equipmentService;
        this.costStandardService = costStandardService;
        this.costService = costService;
        this.scmSnapshotClient = scmSnapshotClient;
    }

    // ---------------------------------------------------------------- 主数据

    @GetMapping("/materials")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<Material>> materials(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String category,
                                                 @RequestParam(required = false) String materialType,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.materials(keyword, category, materialType, status));
    }

    /**
     * 处理相关数据，入参依次为materialId 入参。
     *
     * @param materialId materialId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/materials/{materialId}")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<Material> material(@PathVariable String materialId) {
        return ApiResponse.ok(masterDataService.material(materialId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/materials")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Material> createMaterial(@Valid @RequestBody MaterialRequest request) {
        return ApiResponse.ok(masterDataService.createMaterial(request));
    }

    @PutMapping("/materials/{materialId}")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Material> updateMaterial(@PathVariable String materialId,
                                                @Valid @RequestBody MaterialRequest request) {
        return ApiResponse.ok(masterDataService.updateMaterial(materialId, request));
    }

    @GetMapping("/plants")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<Plant>> plants(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.plants(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/plants")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Plant> createPlant(@Valid @RequestBody PlantRequest request) {
        return ApiResponse.ok(masterDataService.createPlant(request));
    }

    @GetMapping("/workshops")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<Workshop>> workshops(@RequestParam(required = false) String plantId,
                                                 @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(masterDataService.workshops(plantId, keyword));
    }

    /**
     * 创建车间，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 车间
     */
    @PostMapping("/workshops")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Workshop> createWorkshop(@Valid @RequestBody WorkshopRequest request) {
        return ApiResponse.ok(masterDataService.createWorkshop(request));
    }

    @GetMapping("/work-centers")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<WorkCenter>> workCenters(
            @RequestParam(required = false) String workshopId,
            @RequestParam(required = false) String plantId,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(masterDataService.workCenters(workshopId, plantId, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/work-centers")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<WorkCenter> createWorkCenter(@Valid @RequestBody WorkCenterRequest request) {
        return ApiResponse.ok(masterDataService.createWorkCenter(request));
    }

    @GetMapping("/work-centers/{workCenterId}/calendar")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<CalendarDay>> calendar(@PathVariable String workCenterId,
                                                   @RequestParam(required = false) String from,
                                                   @RequestParam(required = false) String to) {
        return ApiResponse.ok(masterDataService.calendar(workCenterId, from, to));
    }

    @PostMapping("/work-centers/{workCenterId}/calendar")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<CalendarDay> upsertCalendarDay(@PathVariable String workCenterId,
                                                      @Valid @RequestBody CalendarDayRequest request) {
        return ApiResponse.ok(masterDataService.upsertCalendarDay(workCenterId, request));
    }

    @GetMapping("/inventory")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<List<Inventory>> inventory(@RequestParam(required = false) String plantId,
                                                  @RequestParam(required = false) String materialId) {
        return ApiResponse.ok(masterDataService.inventory(plantId, materialId));
    }

    /**
     * 从 SCM 只读内部接口同步库存/在途快照（未配置 SCM 地址时返回本地模式）。
     */
    @PostMapping("/inventory/sync")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<InventorySyncResult> syncInventory(@Valid @RequestBody(required = false) String body) {
        return ApiResponse.ok(scmSnapshotClient.sync());
    }

    // ---------------------------------------------------------------- BOM

    @GetMapping("/boms")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<Bom>> boms(@RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String materialId,
                                       @RequestParam(required = false) String status) {
        return ApiResponse.ok(bomService.boms(keyword, materialId, status));
    }

    /**
     * 处理物料清单，入参依次为物料清单。
     *
     * @param bomId 物料清单
     *
     * @return 物料清单
     */
    @GetMapping("/boms/{bomId}")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<Bom> bom(@PathVariable String bomId) {
        return ApiResponse.ok(bomService.bom(bomId));
    }

    /**
     * 处理物料清单，入参依次为物料清单。
     *
     * @param bomId 物料清单
     *
     * @return 物料清单
     */
    @GetMapping("/boms/{bomId}/lines")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<BomLine>> bomLines(@PathVariable String bomId) {
        return ApiResponse.ok(bomService.lines(bomId));
    }

    @GetMapping("/boms/{bomId}/tree")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<BomTree> bomTree(@PathVariable String bomId,
                                        @RequestParam(required = false) String maxLevel) {
        Integer level = maxLevel == null || maxLevel.isBlank() ? null : Integer.valueOf(maxLevel);
        return ApiResponse.ok(bomService.tree(bomId, level));
    }

    /**
     * 创建物料清单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 物料清单
     */
    @PostMapping("/boms")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Bom> createBom(@Valid @RequestBody BomRequest request) {
        return ApiResponse.ok(bomService.create(request));
    }

    /**
     * 更新物料清单，入参依次为物料清单、请求体。
     *
     * @param bomId 物料清单
     *
     * @param request 请求体
     *
     * @return 物料清单
     */
    @PutMapping("/boms/{bomId}")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Bom> updateBom(@PathVariable String bomId, @Valid @RequestBody BomRequest request) {
        return ApiResponse.ok(bomService.update(bomId, request));
    }

    /**
     * 处理物料清单，入参依次为物料清单。
     *
     * @param bomId 物料清单
     *
     * @return 物料清单
     */
    @PostMapping("/boms/{bomId}/release")
    @RequirePermission({"mom:bom:release"})
    public ApiResponse<Bom> releaseBom(@PathVariable String bomId) {
        return ApiResponse.ok(bomService.release(bomId));
    }

    /**
     * 处理物料清单，入参依次为物料清单。
     *
     * @param bomId 物料清单
     *
     * @return 物料清单
     */
    @PostMapping("/boms/{bomId}/obsolete")
    @RequirePermission({"mom:bom:release"})
    public ApiResponse<Bom> obsoleteBom(@PathVariable String bomId) {
        return ApiResponse.ok(bomService.obsolete(bomId));
    }

    // ---------------------------------------------------------------- 工艺路线

    @GetMapping("/routings")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<Routing>> routings(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String materialId,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(routingService.routings(keyword, materialId, status));
    }

    /**
     * 处理路由，入参依次为路由。
     *
     * @param routingId 路由
     *
     * @return 路由
     */
    @GetMapping("/routings/{routingId}")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<Routing> routing(@PathVariable String routingId) {
        return ApiResponse.ok(routingService.routing(routingId));
    }

    /**
     * 创建路由，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 路由
     */
    @PostMapping("/routings")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Routing> createRouting(@Valid @RequestBody RoutingRequest request) {
        return ApiResponse.ok(routingService.create(request));
    }

    @PutMapping("/routings/{routingId}")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Routing> updateRouting(@PathVariable String routingId,
                                              @Valid @RequestBody RoutingRequest request) {
        return ApiResponse.ok(routingService.update(routingId, request));
    }

    /**
     * 处理路由，入参依次为路由。
     *
     * @param routingId 路由
     *
     * @return 路由
     */
    @PostMapping("/routings/{routingId}/release")
    @RequirePermission({"mom:bom:release"})
    public ApiResponse<Routing> releaseRouting(@PathVariable String routingId) {
        return ApiResponse.ok(routingService.release(routingId));
    }

    // ---------------------------------------------------------------- 设计变更 ECN

    @GetMapping("/ecns")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<List<Ecn>> ecns(@RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String status) {
        return ApiResponse.ok(ecnService.ecns(keyword, status));
    }

    /**
     * 处理相关数据，入参依次为ecnId 入参。
     *
     * @param ecnId ecnId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/ecns/{ecnId}")
    @RequirePermission({"mom:bom:read"})
    public ApiResponse<Ecn> ecn(@PathVariable String ecnId) {
        return ApiResponse.ok(ecnService.ecn(ecnId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/ecns")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Ecn> createEcn(@Valid @RequestBody EcnRequest request) {
        return ApiResponse.ok(ecnService.create(request));
    }

    @PostMapping("/ecns/{ecnId}/submit")
    @RequirePermission({"mom:bom:write"})
    public ApiResponse<Ecn> submitEcn(@PathVariable String ecnId,
                                      @Valid @RequestBody(required = false) MomActionRequest request) {
        return ApiResponse.ok(ecnService.submit(ecnId, request));
    }

    @PostMapping("/ecns/{ecnId}/approve")
    @RequirePermission({"mom:bom:release"})
    public ApiResponse<Ecn> approveEcn(@PathVariable String ecnId,
                                       @Valid @RequestBody(required = false) MomActionRequest request) {
        return ApiResponse.ok(ecnService.approve(ecnId, request));
    }

    @PostMapping("/ecns/{ecnId}/reject")
    @RequirePermission({"mom:bom:release"})
    public ApiResponse<Ecn> rejectEcn(@PathVariable String ecnId,
                                      @Valid @RequestBody(required = false) MomActionRequest request) {
        return ApiResponse.ok(ecnService.reject(ecnId, request));
    }

    /**
     * 提交相关数据，入参依次为ecnId 入参。
     *
     * @param ecnId ecnId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/ecns/{ecnId}/apply")
    @RequirePermission({"mom:bom:release"})
    public ApiResponse<Ecn> applyEcn(@PathVariable String ecnId) {
        return ApiResponse.ok(ecnService.apply(ecnId));
    }

    // ---------------------------------------------------------------- 主生产计划 MPS

    @GetMapping("/mps")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<List<Mps>> mpsList(@RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String plantId) {
        return ApiResponse.ok(planningService.mpsList(keyword, status, plantId));
    }

    /**
     * 处理相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/mps/{mpsId}")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<Mps> mps(@PathVariable String mpsId) {
        return ApiResponse.ok(planningService.mps(mpsId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/mps")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<Mps> createMps(@Valid @RequestBody MpsRequest request) {
        return ApiResponse.ok(planningService.create(request));
    }

    @PostMapping("/mps/{mpsId}/lines")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<Mps> addMpsLines(@PathVariable String mpsId,
                                        @Valid @RequestBody List<MpsLineInput> lines) {
        return ApiResponse.ok(planningService.addLines(mpsId, lines));
    }

    /**
     * 处理相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/mps/{mpsId}/release")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<Mps> releaseMps(@PathVariable String mpsId) {
        return ApiResponse.ok(planningService.release(mpsId));
    }

    /**
     * 关闭相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/mps/{mpsId}/close")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<Mps> closeMps(@PathVariable String mpsId) {
        return ApiResponse.ok(planningService.close(mpsId));
    }

    // ---------------------------------------------------------------- MRP / 产能 / APS

    /**
     * 处理相关数据，入参依次为mpsId 入参。
     *
     * @param mpsId mpsId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/mrp/runs")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<List<MrpRun>> mrpRuns(@RequestParam(required = false) String mpsId) {
        return ApiResponse.ok(mrpService.runs(mpsId));
    }

    /**
     * 处理相关数据，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/mrp/runs/{runId}")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<MrpRunDetail> mrpRun(@PathVariable String runId) {
        return ApiResponse.ok(mrpService.runDetail(runId));
    }

    /**
     * 执行相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/mrp/runs")
    @RequirePermission({"mom:plan:run"})
    public ApiResponse<MrpRunDetail> runMrp(@Valid @RequestBody MrpRunRequest request) {
        return ApiResponse.ok(mrpService.run(request));
    }

    @GetMapping("/capacity/loads")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<List<CapacityLoad>> capacityLoads(
            @RequestParam(required = false) String runId,
            @RequestParam(required = false) String plantId) {
        return ApiResponse.ok(capacityService.loads(runId, plantId));
    }

    @PostMapping("/capacity/loads")
    @RequirePermission({"mom:plan:run"})
    public ApiResponse<List<CapacityLoad>> computeCapacityLoads(
            @Valid @RequestBody CapacityLoadRequest request) {
        return ApiResponse.ok(capacityService.computeLoads(request));
    }

    @GetMapping("/schedules")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<List<Schedule>> schedules(@RequestParam(required = false) String runId,
                                                 @RequestParam(required = false) String scheduleNo) {
        return ApiResponse.ok(capacityService.schedules(runId, scheduleNo));
    }

    /**
     * 处理排班，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 排班
     */
    @PostMapping("/schedules")
    @RequirePermission({"mom:plan:run"})
    public ApiResponse<ScheduleResult> schedule(@Valid @RequestBody ScheduleRequest request) {
        return ApiResponse.ok(capacityService.schedule(request));
    }

    // ---------------------------------------------------------------- 生产工单

    @GetMapping("/production-orders")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<List<ProductionOrder>> productionOrders(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String plantId) {
        return ApiResponse.ok(workOrderService.orders(keyword, status, plantId));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/production-orders/{orderId}")
    @RequirePermission({"mom:plan:read"})
    public ApiResponse<ProductionOrder> productionOrder(@PathVariable String orderId) {
        return ApiResponse.ok(workOrderService.order(orderId));
    }

    @PostMapping("/production-orders")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<ProductionOrder> createProductionOrder(
            @Valid @RequestBody ProductionOrderRequest request) {
        return ApiResponse.ok(workOrderService.create(request));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @PostMapping("/production-orders/{orderId}/release")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<ProductionOrder> releaseProductionOrder(@PathVariable String orderId) {
        return ApiResponse.ok(workOrderService.release(orderId));
    }

    @PostMapping("/production-orders/{orderId}/cancel")
    @RequirePermission({"mom:plan:write"})
    public ApiResponse<ProductionOrder> cancelProductionOrder(
            @PathVariable String orderId,
            @Valid @RequestBody(required = false) MomActionRequest request) {
        return ApiResponse.ok(workOrderService.cancel(orderId, request));
    }

    // ---------------------------------------------------------------- MOM-02 车间执行

    @GetMapping("/teams")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<List<Team>> teams(@RequestParam(required = false) String plantId,
                                         @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(executionService.teams(plantId, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/teams")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<Team> createTeam(@Valid @RequestBody TeamRequest request) {
        return ApiResponse.ok(executionService.createTeam(request));
    }

    @GetMapping("/workstations")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<List<Workstation>> workstations(
            @RequestParam(required = false) String workCenterId,
            @RequestParam(required = false) String teamId,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(executionService.workstations(workCenterId, teamId, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/workstations")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<Workstation> createWorkstation(@Valid @RequestBody WorkstationRequest request) {
        return ApiResponse.ok(executionService.createWorkstation(request));
    }

    @GetMapping("/dispatches")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<List<Dispatch>> dispatches(@RequestParam(required = false) String orderId,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(required = false) String teamId,
                                                  @RequestParam(required = false)
                                                  String workstationId) {
        return ApiResponse.ok(executionService.dispatches(orderId, status, teamId, workstationId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/dispatches")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<Dispatch> dispatch(@Valid @RequestBody DispatchRequest request) {
        return ApiResponse.ok(executionService.dispatch(request));
    }

    /**
     * 启动相关数据，入参依次为dispatchId 入参。
     *
     * @param dispatchId dispatchId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/dispatches/{dispatchId}/start")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<Dispatch> startDispatch(@PathVariable String dispatchId) {
        return ApiResponse.ok(executionService.startDispatch(dispatchId));
    }

    /**
     * 处理相关数据，入参依次为dispatchId 入参。
     *
     * @param dispatchId dispatchId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/dispatches/{dispatchId}/complete")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<Dispatch> completeDispatch(@PathVariable String dispatchId) {
        return ApiResponse.ok(executionService.completeDispatch(dispatchId));
    }

    @GetMapping("/production-reports")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<List<ProductionReport>> productionReports(
            @RequestParam(required = false) String orderId,
            @RequestParam(required = false) String dispatchId) {
        return ApiResponse.ok(executionService.reports(orderId, dispatchId));
    }

    @PostMapping("/production-reports")
    @RequirePermission({"mom:execution:report"})
    public ApiResponse<ProductionReport> reportProduction(
            @Valid @RequestBody ProductionReportRequest request) {
        return ApiResponse.ok(executionService.report(request));
    }

    @GetMapping("/barcodes")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<List<Barcode>> barcodes(@RequestParam(required = false) String orderId,
                                               @RequestParam(required = false)
                                               String barcodeType) {
        return ApiResponse.ok(executionService.barcodes(orderId, barcodeType));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/barcodes")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<Barcode> createBarcode(@Valid @RequestBody BarcodeRequest request) {
        return ApiResponse.ok(executionService.createBarcode(request));
    }

    /**
     * 处理相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    @GetMapping("/wip")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<List<Wip>> wip(@RequestParam(required = false) String orderId) {
        return ApiResponse.ok(executionService.wip(orderId));
    }

    @GetMapping("/andon-calls")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<List<AndonCall>> andonCalls(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String orderId) {
        return ApiResponse.ok(executionService.andonCalls(status, orderId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/andon-calls")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<AndonCall> createAndonCall(@Valid @RequestBody AndonCallRequest request) {
        return ApiResponse.ok(executionService.createAndonCall(request));
    }

    /**
     * 处理相关数据，入参依次为callId 入参。
     *
     * @param callId callId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/andon-calls/{callId}/respond")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<AndonCall> respondAndon(@PathVariable String callId) {
        return ApiResponse.ok(executionService.respondAndon(callId));
    }

    @PostMapping("/andon-calls/{callId}/resolve")
    @RequirePermission({"mom:execution:write"})
    public ApiResponse<AndonCall> resolveAndon(
            @PathVariable String callId,
            @Valid @RequestBody(required = false) MomActionRequest request) {
        return ApiResponse.ok(executionService.resolveAndon(callId, request));
    }

    @GetMapping("/execution/dashboard")
    @RequirePermission({"mom:execution:read"})
    public ApiResponse<ExecutionDashboard> executionDashboard(
            @RequestParam(required = false) String plantId) {
        return ApiResponse.ok(executionService.dashboard(plantId));
    }

    // ---------------------------------------------------------------- MOM-03 质量管理

    @GetMapping("/sampling-plans")
    @RequirePermission({"mom:quality:read"})
    public ApiResponse<List<SamplingPlan>> samplingPlans(
            @RequestParam(required = false) String inspectionType,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(qualityService.samplingPlans(inspectionType, status));
    }

    @PostMapping("/sampling-plans")
    @RequirePermission({"mom:quality:write"})
    public ApiResponse<SamplingPlan> createSamplingPlan(
            @Valid @RequestBody SamplingPlanRequest request) {
        return ApiResponse.ok(qualityService.createSamplingPlan(request));
    }

    @GetMapping("/inspections")
    @RequirePermission({"mom:quality:read"})
    public ApiResponse<List<Inspection>> inspections(
            @RequestParam(required = false) String inspectionType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String orderId,
            @RequestParam(required = false) String batchNo) {
        return ApiResponse.ok(qualityService.inspections(inspectionType, status, orderId, batchNo));
    }

    /**
     * 处理相关数据，入参依次为inspectionId 入参。
     *
     * @param inspectionId inspectionId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/inspections/{inspectionId}")
    @RequirePermission({"mom:quality:read"})
    public ApiResponse<Inspection> inspection(@PathVariable String inspectionId) {
        return ApiResponse.ok(qualityService.inspection(inspectionId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/inspections")
    @RequirePermission({"mom:quality:inspect"})
    public ApiResponse<Inspection> createInspection(@Valid @RequestBody InspectionRequest request) {
        return ApiResponse.ok(qualityService.createInspection(request));
    }

    @GetMapping("/ncrs")
    @RequirePermission({"mom:quality:read"})
    public ApiResponse<List<Ncr>> ncrs(@RequestParam(required = false) String status,
                                       @RequestParam(required = false) String orderId) {
        return ApiResponse.ok(qualityService.ncrs(status, orderId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/ncrs")
    @RequirePermission({"mom:quality:write"})
    public ApiResponse<Ncr> createNcr(@Valid @RequestBody NcrRequest request) {
        return ApiResponse.ok(qualityService.createNcr(request));
    }

    @PostMapping("/ncrs/{ncrId}/dispose")
    @RequirePermission({"mom:quality:write"})
    public ApiResponse<Ncr> disposeNcr(@PathVariable String ncrId,
                                       @Valid @RequestBody NcrActionRequest request) {
        return ApiResponse.ok(qualityService.disposeNcr(ncrId, request));
    }

    /**
     * 关闭相关数据，入参依次为ncrId 入参。
     *
     * @param ncrId ncrId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/ncrs/{ncrId}/close")
    @RequirePermission({"mom:quality:write"})
    public ApiResponse<Ncr> closeNcr(@PathVariable String ncrId) {
        return ApiResponse.ok(qualityService.closeNcr(ncrId));
    }

    @GetMapping("/8d-reports")
    @RequirePermission({"mom:quality:read"})
    public ApiResponse<List<EightDReport>> eightDReports(
            @RequestParam(required = false) String ncrId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(qualityService.eightDReports(ncrId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/8d-reports")
    @RequirePermission({"mom:quality:write"})
    public ApiResponse<EightDReport> createEightD(@Valid @RequestBody EightDRequest request) {
        return ApiResponse.ok(qualityService.createEightD(request));
    }

    /**
     * 关闭相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/8d-reports/{reportId}/close")
    @RequirePermission({"mom:quality:write"})
    public ApiResponse<EightDReport> closeEightD(@PathVariable String reportId) {
        return ApiResponse.ok(qualityService.closeEightD(reportId));
    }

    @GetMapping("/traceability")
    @RequirePermission({"mom:quality:read"})
    public ApiResponse<List<TraceabilityRecord>> traceability(
            @RequestParam(required = false) String traceType,
            @RequestParam(required = false) String batchNo,
            @RequestParam(required = false) String serialNo,
            @RequestParam(required = false) String orderId) {
        return ApiResponse.ok(qualityService.traceability(traceType, batchNo, serialNo, orderId));
    }

    @GetMapping("/spc/samples")
    @RequirePermission({"mom:quality:read"})
    public ApiResponse<List<SpcSample>> spcSamples(@RequestParam(required = false) String itemName,
                                                    @RequestParam(required = false)
                                                    String chartType) {
        return ApiResponse.ok(qualityService.spcSamples(itemName, chartType));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/spc/samples")
    @RequirePermission({"mom:quality:inspect"})
    public ApiResponse<SpcSample> recordSpc(@Valid @RequestBody SpcSampleRequest request) {
        return ApiResponse.ok(qualityService.recordSpc(request));
    }

    // ---------------------------------------------------------------- MOM-04 设备与 TPM

    @GetMapping("/equipment")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<List<Equipment>> equipmentList(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String plantId,
            @RequestParam(required = false) String workCenterId) {
        return ApiResponse.ok(equipmentService.equipmentList(keyword, status, plantId,
                workCenterId));
    }

    /**
     * 处理相关数据，入参依次为equipmentId 入参。
     *
     * @param equipmentId equipmentId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/equipment/{equipmentId}")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<Equipment> equipment(@PathVariable String equipmentId) {
        return ApiResponse.ok(equipmentService.equipment(equipmentId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/equipment")
    @RequirePermission({"mom:equipment:write"})
    public ApiResponse<Equipment> createEquipment(@Valid @RequestBody EquipmentRequest request) {
        return ApiResponse.ok(equipmentService.createEquipment(request));
    }

    @GetMapping("/equipment-check-plans")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<List<CheckPlan>> checkPlans(
            @RequestParam(required = false) String equipmentId,
            @RequestParam(required = false) String planType,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(equipmentService.checkPlans(equipmentId, planType, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/equipment-check-plans")
    @RequirePermission({"mom:equipment:write"})
    public ApiResponse<CheckPlan> createCheckPlan(@Valid @RequestBody CheckPlanRequest request) {
        return ApiResponse.ok(equipmentService.createCheckPlan(request));
    }

    @GetMapping("/equipment-check-tasks")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<List<CheckTask>> checkTasks(
            @RequestParam(required = false) String equipmentId,
            @RequestParam(required = false) String planId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(equipmentService.checkTasks(equipmentId, planId, status));
    }

    /**
     * 创建任务，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 任务
     */
    @PostMapping("/equipment-check-tasks")
    @RequirePermission({"mom:equipment:maintain"})
    public ApiResponse<CheckTask> createCheckTask(@Valid @RequestBody CheckTaskRequest request) {
        return ApiResponse.ok(equipmentService.createCheckTask(request));
    }

    @PostMapping("/equipment-check-tasks/{taskId}/execute")
    @RequirePermission({"mom:equipment:maintain"})
    public ApiResponse<CheckTask> executeCheckTask(
            @PathVariable String taskId,
            @Valid @RequestBody CheckTaskResultRequest request) {
        return ApiResponse.ok(equipmentService.executeCheckTask(taskId, request));
    }

    @GetMapping("/maintenance-orders")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<List<MaintenanceOrder>> maintenanceOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String equipmentId) {
        return ApiResponse.ok(equipmentService.maintenanceOrders(status, equipmentId));
    }

    @PostMapping("/maintenance-orders")
    @RequirePermission({"mom:equipment:write"})
    public ApiResponse<MaintenanceOrder> createMaintenanceOrder(
            @Valid @RequestBody MaintenanceOrderRequest request) {
        return ApiResponse.ok(equipmentService.createMaintenanceOrder(request));
    }

    /**
     * 启动相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    @PostMapping("/maintenance-orders/{orderId}/start")
    @RequirePermission({"mom:equipment:maintain"})
    public ApiResponse<MaintenanceOrder> startMaintenance(@PathVariable String orderId) {
        return ApiResponse.ok(equipmentService.startMaintenance(orderId));
    }

    @PostMapping("/maintenance-orders/{orderId}/complete")
    @RequirePermission({"mom:equipment:maintain"})
    public ApiResponse<MaintenanceOrder> completeMaintenance(
            @PathVariable String orderId,
            @Valid @RequestBody(required = false) MaintenanceCompleteRequest request) {
        return ApiResponse.ok(equipmentService.completeMaintenance(orderId, request));
    }

    @GetMapping("/spare-part-issues")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<List<SparePartIssue>> sparePartIssues(
            @RequestParam(required = false) String equipmentId,
            @RequestParam(required = false) String maintenanceOrderId) {
        return ApiResponse.ok(equipmentService.sparePartIssues(equipmentId, maintenanceOrderId));
    }

    @PostMapping("/spare-part-issues")
    @RequirePermission({"mom:equipment:maintain"})
    public ApiResponse<SparePartIssue> createSparePartIssue(
            @Valid @RequestBody SparePartIssueRequest request) {
        return ApiResponse.ok(equipmentService.createSparePartIssue(request));
    }

    @GetMapping("/equipment-downtimes")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<List<EquipmentDowntime>> equipmentDowntimes(
            @RequestParam(required = false) String equipmentId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.ok(equipmentService.downtimes(equipmentId, from, to));
    }

    @PostMapping("/equipment-downtimes")
    @RequirePermission({"mom:equipment:maintain"})
    public ApiResponse<EquipmentDowntime> createEquipmentDowntime(
            @Valid @RequestBody EquipmentDowntimeRequest request) {
        return ApiResponse.ok(equipmentService.createDowntime(request));
    }

    @GetMapping("/equipment/oee")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<EquipmentOee> equipmentOee(@RequestParam String equipmentId,
                                                   @RequestParam(required = false) String from,
                                                   @RequestParam(required = false) String to) {
        return ApiResponse.ok(equipmentService.oee(equipmentId, from, to));
    }

    @GetMapping("/iot/readings")
    @RequirePermission({"mom:equipment:read"})
    public ApiResponse<List<IotReading>> iotReadings(
            @RequestParam(required = false) String equipmentId,
            @RequestParam(required = false) String metric,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.ok(equipmentService.iotReadings(equipmentId, metric, from, to));
    }

    /**
     * 处理采集，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 采集
     */
    @PostMapping("/iot/readings")
    @RequirePermission({"mom:equipment:write"})
    public ApiResponse<IotReading> ingestIotReading(@Valid @RequestBody IotReadingRequest request) {
        return ApiResponse.ok(equipmentService.ingestIot(request));
    }

    // ---------------------------------------------------------------- MOM-V01 制造成本核算

    @GetMapping("/cost/standards")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<List<CostStandard>> costStandards(
            @RequestParam(required = false) String materialId,
            @RequestParam(required = false) String plantId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(costStandardService.standards(materialId, plantId, period, status));
    }

    /**
     * 处理成本，入参依次为standardId 入参。
     *
     * @param standardId standardId 入参
     *
     * @return 成本
     */
    @GetMapping("/cost/standards/{standardId}")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<CostStandard> costStandard(@PathVariable String standardId) {
        return ApiResponse.ok(costStandardService.standard(standardId));
    }

    /**
     * 创建成本，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 成本
     */
    @PostMapping("/cost/standards")
    @RequirePermission({"mom:cost:run"})
    public ApiResponse<CostStandard> createCostStandard(@Valid @RequestBody CostStandardRequest request) {
        return ApiResponse.ok(costStandardService.create(request));
    }

    /**
     * 成本卷积：按生效 BOM 与已发布工艺路线逐层滚算单件标准成本。
     */
    @PostMapping("/cost/standards/rollup")
    @RequirePermission({"mom:cost:run"})
    public ApiResponse<CostStandard> rollupCostStandard(@Valid @RequestBody CostRollupRequest request) {
        return ApiResponse.ok(costStandardService.rollup(request));
    }

    /**
     * 处理成本，入参依次为standardId 入参。
     *
     * @param standardId standardId 入参
     *
     * @return 成本
     */
    @PostMapping("/cost/standards/{standardId}/release")
    @RequirePermission({"mom:cost:run"})
    public ApiResponse<CostStandard> releaseCostStandard(@PathVariable String standardId) {
        return ApiResponse.ok(costStandardService.release(standardId));
    }

    @GetMapping("/cost/collections")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<List<CostCollection>> costCollections(
            @RequestParam(required = false) String orderId,
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(costService.collections(orderId, period));
    }

    /**
     * 处理成本，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 成本
     */
    @PostMapping("/cost/collect")
    @RequirePermission({"mom:cost:run"})
    public ApiResponse<CostCollection> collectCost(@Valid @RequestBody CostCollectRequest request) {
        return ApiResponse.ok(costService.collect(request));
    }

    /**
     * 处理成本，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 成本
     */
    @GetMapping("/cost/runs")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<List<CostRun>> costRuns(@RequestParam(required = false) String period) {
        return ApiResponse.ok(costService.runs(period));
    }

    /**
     * 处理成本，入参依次为runId 入参。
     *
     * @param runId runId 入参
     *
     * @return 成本
     */
    @GetMapping("/cost/runs/{runId}")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<CostRun> costRun(@PathVariable String runId) {
        return ApiResponse.ok(costService.run(runId));
    }

    /**
     * 执行成本，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 成本
     */
    @PostMapping("/cost/run")
    @RequirePermission({"mom:cost:run"})
    public ApiResponse<CostRun> runCostSettlement(@Valid @RequestBody CostRunRequest request) {
        return ApiResponse.ok(costService.settle(request));
    }

    @GetMapping("/cost/orders/{orderId}/variance")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<CostVarianceReport> costVariance(
            @PathVariable String orderId,
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(costService.varianceReport(orderId, period));
    }

    @GetMapping("/cost/orders/{orderId}/restoration")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<CostRestoration> costRestoration(
            @PathVariable String orderId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) BigDecimal quantity) {
        return ApiResponse.ok(costStandardService.restoration(orderId, period, quantity));
    }

    @GetMapping("/cost/wip-balances")
    @RequirePermission({"mom:cost:read"})
    public ApiResponse<List<WipBalance>> wipBalances(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String plantId,
            @RequestParam(required = false) String orderId) {
        return ApiResponse.ok(costService.wipBalances(period, plantId, orderId));
    }
}
