package com.fenglin.cloud.pm.controller;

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
import com.fenglin.cloud.pm.dto.PmConstructionDtos.BoqItem;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.BoqItemRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.ChangeOrder;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.ChangeOrderRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.MeasurementSheet;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.MeasurementSheetRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.OutputValue;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.Subcontract;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractMeasurement;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractMeasurementRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractSettlement;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.SubcontractSettlementRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.VisualProgress;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.VisualProgressRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.WbsProgress;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.WbsProgressRequest;
import com.fenglin.cloud.pm.dto.PmDtos.ActionRequest;
import com.fenglin.cloud.pm.service.PmMeasurementService;
import com.fenglin.cloud.pm.service.PmProgressService;
import com.fenglin.cloud.pm.service.PmSubcontractService;
import com.fenglin.cloud.pm.service.PmSupport;

/**
 * 施工进度计量接口（PM-V01）：工程量清单、WBS/形象进度、变更签证、月度计量、产值与分包结算。
 *
 * <p>权限映射：读取统一使用 {@code pm:project:read}；清单与变更签证写入使用
 * {@code pm:project:write}，进度填报使用 {@code pm:task:write}，计量/产值与分包写入使用
 * {@code pm:revenue:write} / {@code pm:cost:write}；计量、变更签证与结算确认使用
 * {@code pm:project:approve}，避免填报人自审。</p>
 */
@Tag(name = "项目管理 · PmConstruction")
@RestController
@RequestMapping({"/api/v1/pm", "/api/pm"})
public class PmConstructionController {

    private final PmMeasurementService measurementService;
    private final PmProgressService progressService;
    private final PmSubcontractService subcontractService;

    public PmConstructionController(PmMeasurementService measurementService,
                                    PmProgressService progressService,
                                    PmSubcontractService subcontractService) {
        this.measurementService = measurementService;
        this.progressService = progressService;
        this.subcontractService = subcontractService;
    }

    // ---------------------------------------------------------------- 工程量清单

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/boq-items")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<BoqItem>> boqItems(@PathVariable String projectId) {
        return ApiResponse.ok(measurementService.boqItems(projectId));
    }

    @PostMapping("/projects/{projectId}/boq-items")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<BoqItem> createBoqItem(@PathVariable String projectId,
                                              @Valid @RequestBody BoqItemRequest request) {
        return ApiResponse.ok(measurementService.createBoqItem(projectId, request));
    }

    // ---------------------------------------------------------------- 进度填报

    @GetMapping("/projects/{projectId}/wbs-progress")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<WbsProgress>> wbsProgress(@PathVariable String projectId,
                                                      @RequestParam(required = false)
                                                      String period) {
        return ApiResponse.ok(progressService.wbsReports(projectId, period));
    }

    @PostMapping("/projects/{projectId}/wbs-progress")
    @RequirePermission({"pm:task:write"})
    public ApiResponse<WbsProgress> createWbsProgress(@PathVariable String projectId,
                                                      @Valid @RequestBody WbsProgressRequest request) {
        return ApiResponse.ok(progressService.createWbsReport(projectId, request));
    }

    /**
     * 提交相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/wbs-progress/{reportId}/submit")
    @RequirePermission({"pm:task:write"})
    public ApiResponse<WbsProgress> submitWbsProgress(@PathVariable String reportId) {
        return ApiResponse.ok(progressService.submitWbsReport(reportId));
    }

    @PostMapping("/wbs-progress/{reportId}/approve")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<WbsProgress> approveWbsProgress(@PathVariable String reportId,
                                                       @Valid @RequestBody(required = false)
                                                       ActionRequest request) {
        return ApiResponse.ok(progressService.approveWbsReport(reportId, request));
    }

    @PostMapping("/wbs-progress/{reportId}/reject")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<WbsProgress> rejectWbsProgress(@PathVariable String reportId,
                                                      @Valid @RequestBody ActionRequest request) {
        return ApiResponse.ok(progressService.rejectWbsReport(reportId, request));
    }

    @GetMapping("/projects/{projectId}/visual-progress")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<VisualProgress>> visualProgress(@PathVariable String projectId,
                                                            @RequestParam(required = false)
                                                            String period) {
        return ApiResponse.ok(progressService.visualProgress(projectId, period));
    }

    @PostMapping("/projects/{projectId}/visual-progress")
    @RequirePermission({"pm:task:write"})
    public ApiResponse<VisualProgress> createVisualProgress(
            @PathVariable String projectId, @Valid @RequestBody VisualProgressRequest request) {
        return ApiResponse.ok(progressService.createVisualProgress(projectId, request));
    }

    /**
     * 确认相关数据，入参依次为progressId 入参。
     *
     * @param progressId progressId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/visual-progress/{progressId}/confirm")
    @RequirePermission({"pm:task:write"})
    public ApiResponse<VisualProgress> confirmVisualProgress(@PathVariable String progressId) {
        return ApiResponse.ok(progressService.confirmVisualProgress(progressId));
    }

    // ---------------------------------------------------------------- 变更签证

    @GetMapping("/projects/{projectId}/change-orders")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<ChangeOrder>> changeOrders(@PathVariable String projectId,
                                                       @RequestParam(required = false)
                                                       String status) {
        return ApiResponse.ok(measurementService.changeOrders(projectId, status));
    }

    @PostMapping("/projects/{projectId}/change-orders")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<ChangeOrder> createChangeOrder(@PathVariable String projectId,
                                                      @Valid @RequestBody ChangeOrderRequest request) {
        return ApiResponse.ok(measurementService.createChangeOrder(projectId, request));
    }

    /**
     * 提交订单，入参依次为changeId 入参。
     *
     * @param changeId changeId 入参
     *
     * @return 订单
     */
    @PostMapping("/change-orders/{changeId}/submit")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<ChangeOrder> submitChangeOrder(@PathVariable String changeId) {
        return ApiResponse.ok(measurementService.submitChangeOrder(changeId));
    }

    @PostMapping("/change-orders/{changeId}/approve")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<ChangeOrder> approveChangeOrder(@PathVariable String changeId,
                                                       @Valid @RequestBody(required = false)
                                                       ActionRequest request) {
        return ApiResponse.ok(measurementService.decideChangeOrder(changeId, true, request));
    }

    @PostMapping("/change-orders/{changeId}/reject")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<ChangeOrder> rejectChangeOrder(@PathVariable String changeId,
                                                      @Valid @RequestBody ActionRequest request) {
        return ApiResponse.ok(measurementService.decideChangeOrder(changeId, false, request));
    }

    // ---------------------------------------------------------------- 月度计量与产值

    @GetMapping("/projects/{projectId}/measurement-sheets")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<MeasurementSheet>> measurementSheets(
            @PathVariable String projectId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(measurementService.measurementSheets(projectId, period, status));
    }

    @PostMapping("/measurement/sheets")
    @RequirePermission({"pm:revenue:write"})
    public ApiResponse<MeasurementSheet> createMeasurementSheet(
            @Valid @RequestBody MeasurementSheetRequest request) {
        return ApiResponse.ok(measurementService.createMeasurementSheet(request));
    }

    /**
     * 处理相关数据，入参依次为sheetId 入参。
     *
     * @param sheetId sheetId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/measurement/sheets/{sheetId}")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<MeasurementSheet> measurementSheet(@PathVariable String sheetId) {
        return ApiResponse.ok(measurementService.measurementSheet(sheetId));
    }

    /**
     * 提交相关数据，入参依次为sheetId 入参。
     *
     * @param sheetId sheetId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/measurement/sheets/{sheetId}/submit")
    @RequirePermission({"pm:revenue:write"})
    public ApiResponse<MeasurementSheet> submitMeasurementSheet(@PathVariable String sheetId) {
        return ApiResponse.ok(measurementService.submitMeasurementSheet(sheetId));
    }

    @PostMapping("/measurement/sheets/{sheetId}/approve")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<MeasurementSheet> approveMeasurementSheet(
            @PathVariable String sheetId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(measurementService.approveMeasurementSheet(sheetId, request));
    }

    @PostMapping("/measurement/sheets/{sheetId}/reject")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<MeasurementSheet> rejectMeasurementSheet(
            @PathVariable String sheetId, @Valid @RequestBody ActionRequest request) {
        return ApiResponse.ok(measurementService.rejectMeasurementSheet(sheetId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/output-value")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<OutputValue> outputValue(@PathVariable String projectId) {
        return ApiResponse.ok(measurementService.outputValue(projectId));
    }

    // ---------------------------------------------------------------- 分包合同、计量与结算

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/subcontracts")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Subcontract>> subcontracts(@PathVariable String projectId) {
        return ApiResponse.ok(subcontractService.subcontracts(projectId));
    }

    @PostMapping("/projects/{projectId}/subcontracts")
    @RequirePermission({"pm:cost:write"})
    public ApiResponse<Subcontract> createSubcontract(@PathVariable String projectId,
                                                      @Valid @RequestBody SubcontractRequest request) {
        return ApiResponse.ok(subcontractService.createSubcontract(projectId, request));
    }

    @GetMapping("/subcontracts/{subcontractId}/measurements")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<SubcontractMeasurement>> subcontractMeasurements(
            @PathVariable String subcontractId) {
        return ApiResponse.ok(subcontractService.measurements(subcontractId));
    }

    @PostMapping("/subcontracts/{subcontractId}/measurements")
    @RequirePermission({"pm:cost:write"})
    public ApiResponse<SubcontractMeasurement> createSubcontractMeasurement(
            @PathVariable String subcontractId,
            @Valid @RequestBody SubcontractMeasurementRequest request) {
        return ApiResponse.ok(subcontractService.createMeasurement(subcontractId, request));
    }

    @PostMapping("/subcontract-measurements/{measurementId}/confirm")
    @RequirePermission({"pm:cost:write"})
    public ApiResponse<SubcontractMeasurement> confirmSubcontractMeasurement(
            @PathVariable String measurementId) {
        return ApiResponse.ok(subcontractService.confirmMeasurement(measurementId));
    }

    @GetMapping("/subcontracts/{subcontractId}/settlements")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<SubcontractSettlement>> subcontractSettlements(
            @PathVariable String subcontractId) {
        return ApiResponse.ok(subcontractService.settlements(subcontractId));
    }

    @PostMapping("/subcontracts/{subcontractId}/settlements")
    @RequirePermission({"pm:cost:write"})
    public ApiResponse<SubcontractSettlement> createSubcontractSettlement(
            @PathVariable String subcontractId,
            @Valid @RequestBody SubcontractSettlementRequest request) {
        return ApiResponse.ok(subcontractService.createSettlement(subcontractId, request));
    }

    /** 契约路径兼容：分包结算单统一入口，subcontractId 放在请求体。 */
    @PostMapping("/settlements")
    @RequirePermission({"pm:cost:write"})
    public ApiResponse<SubcontractSettlement> createSettlement(
            @Valid @RequestBody SubcontractSettlementRequest request) {
        String subcontractId = PmSupport.requireText(request.subcontractId(), "分包合同");
        return ApiResponse.ok(subcontractService.createSettlement(subcontractId, request));
    }

    @PostMapping("/settlements/{settlementId}/confirm")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<SubcontractSettlement> confirmSettlement(
            @PathVariable String settlementId) {
        return ApiResponse.ok(subcontractService.confirmSettlement(settlementId));
    }
}
