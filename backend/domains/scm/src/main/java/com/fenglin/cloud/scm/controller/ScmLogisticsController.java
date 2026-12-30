package com.fenglin.cloud.scm.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.scm.dto.ScmDtos.ScmActionRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.Carrier;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.CarrierLane;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.CarrierLaneRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.CarrierRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightReconcileRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlement;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlementDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlementRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.Shipment;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentAssignmentRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDeliverRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDepartRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentPage;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentTrack;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentTrackRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportClaimRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportException;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportExceptionRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlan;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanPage;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanRequest;
import com.fenglin.cloud.scm.service.ScmLogisticsService;

/**
 * 物流与运输（SCM-04）对外接口，契约见 ecosystem/contracts/openapi/scm.yaml。
 * 权限点：scm:logistics:read/write/settle。
 */
@Tag(name = "供应链 · ScmLogistics")
@RestController
@RequestMapping({"/api/v1/scm", "/api/scm"})
public class ScmLogisticsController {

    private final ScmLogisticsService logisticsService;

    public ScmLogisticsController(ScmLogisticsService logisticsService) {
        this.logisticsService = logisticsService;
    }

    // ---------------------------------------------------------------- 承运商与线路

    @GetMapping("/carriers")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<List<Carrier>> carriers(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(logisticsService.carriers(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/carriers")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<Carrier> createCarrier(@Valid @RequestBody CarrierRequest request) {
        return ApiResponse.ok(logisticsService.createCarrier(request));
    }

    @PutMapping("/carriers/{carrierId}")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<Carrier> updateCarrier(@PathVariable String carrierId,
                                              @Valid @RequestBody CarrierRequest request) {
        return ApiResponse.ok(logisticsService.updateCarrier(carrierId, request));
    }

    /**
     * 处理相关数据，入参依次为carrierId 入参。
     *
     * @param carrierId carrierId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/carriers/{carrierId}/lanes")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<List<CarrierLane>> lanes(@PathVariable String carrierId) {
        return ApiResponse.ok(logisticsService.lanes(carrierId));
    }

    @PostMapping("/carriers/{carrierId}/lanes")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<CarrierLane> createLane(@PathVariable String carrierId,
                                               @Valid @RequestBody CarrierLaneRequest request) {
        return ApiResponse.ok(logisticsService.createLane(carrierId, request));
    }

    // ---------------------------------------------------------------- 运输计划与配载

    @GetMapping("/transport-plans")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<TransportPlanPage> plans(@RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String carrierId,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        return ApiResponse.ok(logisticsService.plans(keyword, status, carrierId, page, size));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/transport-plans/{planId}")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<TransportPlanDetail> plan(@PathVariable String planId) {
        return ApiResponse.ok(logisticsService.planDetail(planId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/transport-plans")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<TransportPlanDetail> createPlan(@Valid @RequestBody TransportPlanRequest request) {
        return ApiResponse.ok(logisticsService.createPlan(request));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/transport-plans/{planId}/dispatch")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<Shipment> dispatchPlan(@PathVariable String planId) {
        return ApiResponse.ok(logisticsService.dispatchPlan(planId));
    }

    @PostMapping("/transport-plans/{planId}/cancel")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<TransportPlan> cancelPlan(
            @PathVariable String planId,
            @Valid @RequestBody(required = false) ScmActionRequest request) {
        return ApiResponse.ok(logisticsService.cancelPlan(planId,
                request == null ? null : request.reason()));
    }

    // ---------------------------------------------------------------- 运单与轨迹

    @GetMapping("/shipments")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<ShipmentPage> shipments(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String carrierId,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(logisticsService.shipments(keyword, status, carrierId, page, size));
    }

    /**
     * 处理相关数据，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/shipments/{shipmentId}")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<ShipmentDetail> shipment(@PathVariable String shipmentId) {
        return ApiResponse.ok(logisticsService.shipmentDetail(shipmentId));
    }

    @PostMapping("/shipments/{shipmentId}/tracks")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<ShipmentTrack> addTrack(@PathVariable String shipmentId,
                                               @Valid @RequestBody ShipmentTrackRequest request) {
        return ApiResponse.ok(logisticsService.addTrack(shipmentId, request));
    }

    @PatchMapping("/shipments/{shipmentId}/assignment")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<Shipment> assignShipment(@PathVariable String shipmentId,
                                               @Valid @RequestBody ShipmentAssignmentRequest request) {
        return ApiResponse.ok(logisticsService.assignShipment(shipmentId,
                request == null ? null : request.driver(),
                request == null ? null : request.vehicleNo()));
    }

    @PostMapping("/shipments/{shipmentId}/depart")    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<Shipment> depart(@PathVariable String shipmentId,
                                        @Valid @RequestBody(required = false) ShipmentDepartRequest request) {
        return ApiResponse.ok(logisticsService.depart(shipmentId, request));
    }

    @PostMapping("/shipments/{shipmentId}/deliver")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<Shipment> deliver(@PathVariable String shipmentId,
                                         @Valid @RequestBody ShipmentDeliverRequest request) {
        return ApiResponse.ok(logisticsService.deliver(shipmentId, request));
    }

    /**
     * 计算相关数据，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/shipments/{shipmentId}/freight/calculate")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<Shipment> calculateFreight(@PathVariable String shipmentId) {
        return ApiResponse.ok(logisticsService.calculateFreight(shipmentId));
    }

    // ---------------------------------------------------------------- 运费结算与对账

    @GetMapping("/freight-settlements")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<List<FreightSettlement>> settlements(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String carrierId,
            @RequestParam(required = false) String periodNo) {
        return ApiResponse.ok(logisticsService.settlements(status, carrierId, periodNo));
    }

    /**
     * 处理相关数据，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/freight-settlements/{settlementId}")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<FreightSettlementDetail> settlement(@PathVariable String settlementId) {
        return ApiResponse.ok(logisticsService.settlementDetail(settlementId));
    }

    @PostMapping("/freight-settlements")
    @RequirePermission({"scm:logistics:settle"})
    public ApiResponse<FreightSettlementDetail> createSettlement(
            @Valid @RequestBody FreightSettlementRequest request) {
        return ApiResponse.ok(logisticsService.createSettlement(request));
    }

    @PostMapping("/freight-settlements/{settlementId}/reconcile")
    @RequirePermission({"scm:logistics:settle"})
    public ApiResponse<FreightSettlementDetail> reconcile(
            @PathVariable String settlementId,
            @Valid @RequestBody(required = false) FreightReconcileRequest request) {
        return ApiResponse.ok(logisticsService.reconcile(settlementId, request));
    }

    @PostMapping("/freight-settlements/{settlementId}/confirm")
    @RequirePermission({"scm:logistics:settle"})
    public ApiResponse<FreightSettlementDetail> confirmSettlement(
            @PathVariable String settlementId) {
        return ApiResponse.ok(logisticsService.confirmSettlement(settlementId));
    }

    // ---------------------------------------------------------------- 运输异常与赔付

    @GetMapping("/transport-exceptions")
    @RequirePermission({"scm:logistics:read"})
    public ApiResponse<List<TransportException>> exceptions(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String shipmentId,
            @RequestParam(required = false) String type) {
        return ApiResponse.ok(logisticsService.exceptions(status, shipmentId, type));
    }

    @PostMapping("/transport-exceptions")
    @RequirePermission({"scm:logistics:write"})
    public ApiResponse<TransportException> raiseException(
            @Valid @RequestBody TransportExceptionRequest request) {
        return ApiResponse.ok(logisticsService.raiseException(request));
    }

    @PostMapping("/transport-exceptions/{exceptionId}/claim")
    @RequirePermission({"scm:logistics:settle"})
    public ApiResponse<TransportException> claim(@PathVariable String exceptionId,
                                                 @Valid @RequestBody TransportClaimRequest request) {
        return ApiResponse.ok(logisticsService.claim(exceptionId, request));
    }

    /**
     * 关闭异常，入参依次为异常。
     *
     * @param exceptionId 异常
     *
     * @return 异常
     */
    @PostMapping("/transport-exceptions/{exceptionId}/close")
    @RequirePermission({"scm:logistics:settle"})
    public ApiResponse<TransportException> closeException(@PathVariable String exceptionId) {
        return ApiResponse.ok(logisticsService.closeException(exceptionId));
    }
}
