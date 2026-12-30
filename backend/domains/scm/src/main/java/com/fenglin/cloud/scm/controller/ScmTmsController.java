package com.fenglin.cloud.scm.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAdjustRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAlert;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAlertActionRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAlertPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAssignRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsCancelRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsCompleteRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsConfirmRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatch;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatchDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatchPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatchRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDriverShift;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDriverShiftRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsGeofence;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsGeofenceRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOptimizeRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOptimizeResult;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrder;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsReassignRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsSplitRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsStartRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTelemetryRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTelemetryResult;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTemperatureResponse;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTrackResponse;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsVehicle;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsVehicleRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsVersionRequest;
import com.fenglin.cloud.scm.service.ScmTmsDispatchService;
import com.fenglin.cloud.scm.service.ScmTmsOrderService;
import com.fenglin.cloud.scm.service.ScmTmsTrackingService;

/**
 * 物流运输闭环 MVP 接口：SCM-V01a 订单、SCM-V01b 调度派车、SCM-V02 轨迹围栏温控。
 * 路径与 docs/vertical-prd/contracts/logistics.openapi.yaml 保持一致。
 */
@Tag(name = "供应链 · ScmTms")
@RestController
@RequestMapping({"/api/v1/scm", "/api/scm"})
public class ScmTmsController {

    private final ScmTmsOrderService orderService;
    private final ScmTmsDispatchService dispatchService;
    private final ScmTmsTrackingService trackingService;

    public ScmTmsController(ScmTmsOrderService orderService,
                            ScmTmsDispatchService dispatchService,
                            ScmTmsTrackingService trackingService) {
        this.orderService = orderService;
        this.dispatchService = dispatchService;
        this.trackingService = trackingService;
    }

    // ---------------------------------------------------------------- 运输订单

    @GetMapping("/tms/orders")
    @RequirePermission({"scm:tms:order:read"})
    public ApiResponse<TmsOrderPage> orders(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String siteId,
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) String deliveryFrom,
            @RequestParam(required = false) String deliveryTo,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(orderService.orders(keyword, status, siteId, customerId, sourceType,
                deliveryFrom, deliveryTo, page, size));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/tms/orders")
    @RequirePermission({"scm:tms:order:write"})
    public ApiResponse<TmsOrderDetail> createOrder(@Valid @RequestBody TmsOrderRequest request) {
        return ApiResponse.ok(orderService.create(request));
    }

    @PostMapping("/tms/orders/search")
    @RequirePermission({"scm:tms:order:read"})
    public ApiResponse<List<TmsOrder>> searchOrders(@Valid @RequestBody(required = false)
                                                    Map<String, Object> request) {
        @SuppressWarnings("unchecked")
        List<String> orderNos = request == null ? null : (List<String>) request.get("orderNos");
        @SuppressWarnings("unchecked")
        List<String> statuses = request == null ? null : (List<String>) request.get("statuses");
        @SuppressWarnings("unchecked")
        List<String> cities = request == null ? null : (List<String>) request.get("cities");
        String customerId = request == null ? null
                : request.get("customerId") == null ? null : String.valueOf(request.get("customerId"));
        Integer limit = request == null || request.get("limit") == null ? null
                : ((Number) request.get("limit")).intValue();
        return ApiResponse.ok(orderService.searchOrders(orderNos, statuses, cities, customerId,
                limit));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/tms/orders/{orderId}")
    @RequirePermission({"scm:tms:order:read"})
    public ApiResponse<TmsOrderDetail> order(@PathVariable String orderId) {
        return ApiResponse.ok(orderService.detail(orderId));
    }

    @PutMapping("/tms/orders/{orderId}")
    @RequirePermission({"scm:tms:order:write"})
    public ApiResponse<TmsOrderDetail> updateOrder(@PathVariable String orderId,
                                                   @RequestParam(required = false) Integer version,
                                                   @Valid @RequestBody TmsOrderRequest request) {
        return ApiResponse.ok(orderService.update(orderId, request, version));
    }

    @PostMapping("/tms/orders/{orderId}/submit")
    @RequirePermission({"scm:tms:order:write"})
    public ApiResponse<TmsOrderDetail> submitOrder(@PathVariable String orderId,
                                                   @Valid @RequestBody(required = false)
                                                   TmsVersionRequest request) {
        return ApiResponse.ok(orderService.submit(orderId, request == null ? null : request.version()));
    }

    @PostMapping("/tms/orders/{orderId}/confirm")
    @RequirePermission({"scm:tms:order:write"})
    public ApiResponse<TmsOrderDetail> confirmOrder(@PathVariable String orderId,
                                                    @Valid @RequestBody(required = false)
                                                    TmsConfirmRequest request) {
        return ApiResponse.ok(orderService.confirm(orderId, request));
    }

    @PostMapping("/tms/orders/{orderId}/cancel")
    @RequirePermission({"scm:tms:order:write"})
    public ApiResponse<TmsOrderDetail> cancelOrder(@PathVariable String orderId,
                                                   @Valid @RequestBody(required = false)
                                                   TmsCancelRequest request) {
        return ApiResponse.ok(orderService.cancel(orderId, request == null ? null : request.reason(),
                request == null ? null : request.cancelPlan(),
                request == null ? null : request.version()));
    }

    @PostMapping("/tms/orders/{orderId}/split")
    @RequirePermission({"scm:tms:order:write"})
    public ApiResponse<TmsOrderDetail> splitOrder(@PathVariable String orderId,
                                                  @Valid @RequestBody TmsSplitRequest request) {
        return ApiResponse.ok(orderService.split(orderId, request));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @PostMapping("/tms/orders/{orderId}/resync")
    @RequirePermission({"scm:tms:order:write"})
    public ApiResponse<TmsOrderDetail> resyncOrder(@PathVariable String orderId) {
        return ApiResponse.ok(orderService.resync(orderId));
    }

    // ---------------------------------------------------------------- 调度与派车

    @GetMapping("/tms/dispatches")
    @RequirePermission({"scm:tms:dispatch:read"})
    public ApiResponse<TmsDispatchPage> dispatches(
            @RequestParam(required = false) String dispatchDate,
            @RequestParam(required = false) String siteId,
            @RequestParam(required = false) String vehicleId,
            @RequestParam(required = false) String driverId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(dispatchService.dispatches(dispatchDate, siteId, vehicleId, driverId,
                status, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/tms/dispatches")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsDispatchDetail> createDispatch(@Valid @RequestBody TmsDispatchRequest request) {
        return ApiResponse.ok(dispatchService.createDispatch(request));
    }

    /**
     * 处理相关数据，入参依次为dispatchId 入参。
     *
     * @param dispatchId dispatchId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/tms/dispatches/{dispatchId}")
    @RequirePermission({"scm:tms:dispatch:read"})
    public ApiResponse<TmsDispatchDetail> dispatch(@PathVariable String dispatchId) {
        return ApiResponse.ok(dispatchService.detail(dispatchId));
    }

    @PostMapping("/tms/dispatches/{dispatchId}/assign")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsDispatchDetail> assign(@PathVariable String dispatchId,
                                                 @Valid @RequestBody TmsAssignRequest request) {
        return ApiResponse.ok(dispatchService.assign(dispatchId, request));
    }

    @PostMapping("/tms/dispatches/{dispatchId}/reassign")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsDispatchDetail> reassign(@PathVariable String dispatchId,
                                                   @Valid @RequestBody TmsReassignRequest request) {
        return ApiResponse.ok(dispatchService.reassign(dispatchId, request));
    }

    @PostMapping("/tms/dispatches/{dispatchId}/start")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsDispatchDetail> start(@PathVariable String dispatchId,
                                                @Valid @RequestBody(required = false)
                                                TmsStartRequest request) {
        return ApiResponse.ok(dispatchService.start(dispatchId, request == null
                ? new TmsStartRequest(null, null, null) : request));
    }

    @PostMapping("/tms/dispatches/{dispatchId}/complete")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsDispatchDetail> complete(@PathVariable String dispatchId,
                                                   @Valid @RequestBody(required = false)
                                                   TmsCompleteRequest request) {
        return ApiResponse.ok(dispatchService.complete(dispatchId, request == null
                ? new TmsCompleteRequest(null, null, null, null, null, null) : request));
    }

    @PostMapping("/tms/dispatches/{dispatchId}/adjust")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsDispatchDetail> adjust(@PathVariable String dispatchId,
                                                 @Valid @RequestBody TmsAdjustRequest request) {
        return ApiResponse.ok(dispatchService.adjust(dispatchId, request));
    }

    @PostMapping("/tms/dispatches/{dispatchId}/cancel")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsDispatch> cancelDispatch(@PathVariable String dispatchId,
                                                   @Valid @RequestBody(required = false)
                                                   TmsCancelRequest request) {
        return ApiResponse.ok(dispatchService.cancel(dispatchId,
                request == null ? null : request.reason(),
                request == null ? null : request.version()));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/tms/dispatch/routes/optimize")
    @RequirePermission({"scm:tms:dispatch:write"})
    public ApiResponse<TmsOptimizeResult> optimize(@Valid @RequestBody TmsOptimizeRequest request) {
        return ApiResponse.ok(dispatchService.optimize(request));
    }

    @GetMapping("/tms/vehicles")
    @RequirePermission({"scm:tms:vehicle:read"})
    public ApiResponse<List<TmsVehicle>> vehicles(@RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String siteId,
                                                  @RequestParam(required = false) String status) {
        return ApiResponse.ok(dispatchService.vehicles(keyword, siteId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/tms/vehicles")
    @RequirePermission({"scm:tms:vehicle:write"})
    public ApiResponse<TmsVehicle> createVehicle(@Valid @RequestBody TmsVehicleRequest request) {
        return ApiResponse.ok(dispatchService.createVehicle(request));
    }

    @PutMapping("/tms/vehicles/{vehicleId}")
    @RequirePermission({"scm:tms:vehicle:write"})
    public ApiResponse<TmsVehicle> updateVehicle(@PathVariable String vehicleId,
                                                 @RequestParam(required = false) Integer version,
                                                 @Valid @RequestBody TmsVehicleRequest request) {
        return ApiResponse.ok(dispatchService.updateVehicle(vehicleId, request, version));
    }

    @GetMapping("/tms/driver-shifts")
    @RequirePermission({"scm:tms:shift:read"})
    public ApiResponse<List<TmsDriverShift>> shifts(@RequestParam(required = false) String driverId,
                                                    @RequestParam(required = false) String shiftDate) {
        return ApiResponse.ok(dispatchService.shifts(driverId, shiftDate));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/tms/driver-shifts")
    @RequirePermission({"scm:tms:shift:write"})
    public ApiResponse<TmsDriverShift> createShift(@Valid @RequestBody TmsDriverShiftRequest request) {
        return ApiResponse.ok(dispatchService.createShift(request));
    }

    @PostMapping("/tms/driver-shifts/{shiftId}/close")
    @RequirePermission({"scm:tms:shift:write"})
    public ApiResponse<TmsDriverShift> closeShift(@PathVariable String shiftId,
                                                  @Valid @RequestBody(required = false)
                                                  TmsVersionRequest request) {
        return ApiResponse.ok(dispatchService.closeShift(shiftId,
                request == null ? null : request.version()));
    }

    // ---------------------------------------------------------------- 轨迹、围栏、温控

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/tms/telemetry")
    @RequirePermission({"scm:tms:telemetry:write"})
    public ApiResponse<TmsTelemetryResult> telemetry(@Valid @RequestBody TmsTelemetryRequest request) {
        return ApiResponse.ok(trackingService.ingest(request));
    }

    /**
     * 处理相关数据，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/tms/shipments/{shipmentId}/track")
    @RequirePermission({"scm:tms:track:read"})
    public ApiResponse<TmsTrackResponse> track(@PathVariable String shipmentId) {
        return ApiResponse.ok(trackingService.track(shipmentId));
    }

    /**
     * 处理相关数据，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/tms/shipments/{shipmentId}/temperatures")
    @RequirePermission({"scm:tms:track:read"})
    public ApiResponse<TmsTemperatureResponse> temperatures(@PathVariable String shipmentId) {
        return ApiResponse.ok(trackingService.temperatures(shipmentId));
    }

    /**
     * 导出相关数据，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/tms/shipments/{shipmentId}/temperatures/export")
    @RequirePermission({"scm:tms:track:read"})
    public ResponseEntity<byte[]> exportTemperatures(@PathVariable String shipmentId) {
        String csv = trackingService.exportTemperatures(shipmentId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"temperature-" + shipmentId + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/tms/geofences")
    @RequirePermission({"scm:tms:geofence:read"})
    public ApiResponse<List<TmsGeofence>> geofences(@RequestParam(required = false) String siteId,
                                                    @RequestParam(required = false) String purpose,
                                                    @RequestParam(required = false) String status) {
        return ApiResponse.ok(trackingService.geofences(siteId, purpose, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/tms/geofences")
    @RequirePermission({"scm:tms:geofence:write"})
    public ApiResponse<TmsGeofence> createGeofence(@Valid @RequestBody TmsGeofenceRequest request) {
        return ApiResponse.ok(trackingService.createGeofence(request));
    }

    @PutMapping("/tms/geofences/{geofenceId}")
    @RequirePermission({"scm:tms:geofence:write"})
    public ApiResponse<TmsGeofence> updateGeofence(@PathVariable String geofenceId,
                                                   @RequestParam(required = false) Integer version,
                                                   @Valid @RequestBody TmsGeofenceRequest request) {
        return ApiResponse.ok(trackingService.updateGeofence(geofenceId, request, version));
    }

    @PostMapping("/tms/geofences/{geofenceId}/disable")
    @RequirePermission({"scm:tms:geofence:write"})
    public ApiResponse<TmsGeofence> disableGeofence(@PathVariable String geofenceId,
                                                    @Valid @RequestBody(required = false)
                                                    TmsVersionRequest request) {
        return ApiResponse.ok(trackingService.disableGeofence(geofenceId,
                request == null ? null : request.version()));
    }

    @GetMapping("/tms/alerts")
    @RequirePermission({"scm:tms:alert:read"})
    public ApiResponse<TmsAlertPage> alerts(@RequestParam(required = false) String alertType,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String shipmentId,
                                            @RequestParam(required = false) String page,
                                            @RequestParam(required = false) String size) {
        return ApiResponse.ok(trackingService.alerts(alertType, status, shipmentId, page, size));
    }

    @PostMapping("/tms/alerts/{alertId}/ack")
    @RequirePermission({"scm:tms:alert:write"})
    public ApiResponse<TmsAlert> ackAlert(@PathVariable String alertId,
                                          @Valid @RequestBody(required = false)
                                          TmsAlertActionRequest request) {
        return ApiResponse.ok(trackingService.ackAlert(alertId,
                request == null ? null : request.remark()));
    }

    @PostMapping("/tms/alerts/{alertId}/close")
    @RequirePermission({"scm:tms:alert:write"})
    public ApiResponse<TmsAlert> closeAlert(@PathVariable String alertId,
                                            @Valid @RequestBody(required = false)
                                            TmsAlertActionRequest request) {
        return ApiResponse.ok(trackingService.closeAlert(alertId,
                request == null ? null : request.remark()));
    }

    @PostMapping("/tms/alerts/{alertId}/escalate")
    @RequirePermission({"scm:tms:alert:write"})
    public ApiResponse<TmsAlert> escalateAlert(@PathVariable String alertId,
                                               @Valid @RequestBody(required = false)
                                               TmsAlertActionRequest request) {
        return ApiResponse.ok(trackingService.escalateAlert(alertId,
                request == null ? null : request.remark(),
                request == null ? null : request.claimAmount()));
    }
}
