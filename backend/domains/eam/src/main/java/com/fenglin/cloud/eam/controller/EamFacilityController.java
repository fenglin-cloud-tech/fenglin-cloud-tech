package com.fenglin.cloud.eam.controller;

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
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AcceptRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRecord;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRecordPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRule;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AccessRuleRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AssignRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Booking;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BookingPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BookingRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Building;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BuildingDetail;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BuildingRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CancelRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CheckInRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CloseRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CompleteRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyAllocation;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyAllocationRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyAllocationResult;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyMeter;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyMeterRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyReading;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.EnergyReadingRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.FacilityMeta;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.FacilityOverview;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Floor;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.FloorRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.MeetingRoom;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.MeetingRoomRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Occupancy;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Option;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Room;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.RoomRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Visitor;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.VisitorPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.VisitorRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrder;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrderPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrderRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Workstation;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkstationRequest;
import com.fenglin.cloud.eam.service.EamAccessService;
import com.fenglin.cloud.eam.service.EamBookingService;
import com.fenglin.cloud.eam.service.EamEnergyService;
import com.fenglin.cloud.eam.service.EamFacilityOverviewService;
import com.fenglin.cloud.eam.service.EamSpaceService;
import com.fenglin.cloud.eam.service.EamVisitorService;
import com.fenglin.cloud.eam.service.EamWorkOrderService;

/**
 * 设施与空间对外接口（EAM-02），契约见 ecosystem/contracts/openapi/eam.yaml。
 * 权限点：eam:facility:read / eam:facility:write / eam:facility:book /
 * eam:visitor:read / eam:visitor:write。
 */
@Tag(name = "设备资产 · EamFacility")
@RestController
@RequestMapping({"/api/v1/eam/facility", "/api/eam/facility"})
public class EamFacilityController {

    private final EamSpaceService spaceService;
    private final EamBookingService bookingService;
    private final EamAccessService accessService;
    private final EamVisitorService visitorService;
    private final EamEnergyService energyService;
    private final EamWorkOrderService workOrderService;
    private final EamFacilityOverviewService overviewService;

    public EamFacilityController(EamSpaceService spaceService,
                                 EamBookingService bookingService,
                                 EamAccessService accessService,
                                 EamVisitorService visitorService,
                                 EamEnergyService energyService,
                                 EamWorkOrderService workOrderService,
                                 EamFacilityOverviewService overviewService) {
        this.spaceService = spaceService;
        this.bookingService = bookingService;
        this.accessService = accessService;
        this.visitorService = visitorService;
        this.energyService = energyService;
        this.workOrderService = workOrderService;
        this.overviewService = overviewService;
    }

    // ---------------------------------------------------------------- 楼宇 / 楼层 / 房间

    @GetMapping("/buildings")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<Building>> buildings(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(spaceService.buildings(keyword, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/buildings")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<Building> createBuilding(@Valid @RequestBody BuildingRequest request) {
        return ApiResponse.ok(spaceService.createBuilding(request));
    }

    /**
     * 处理相关数据，入参依次为buildingId 入参。
     *
     * @param buildingId buildingId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/buildings/{buildingId}")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<BuildingDetail> building(@PathVariable String buildingId) {
        return ApiResponse.ok(spaceService.buildingDetail(buildingId));
    }

    @GetMapping("/floors")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<Floor>> floors(@RequestParam(required = false) String buildingId,
                                           @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(spaceService.floors(buildingId, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/floors")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<Floor> createFloor(@Valid @RequestBody FloorRequest request) {
        return ApiResponse.ok(spaceService.createFloor(request));
    }

    @GetMapping("/rooms")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<Room>> rooms(@RequestParam(required = false) String buildingId,
                                         @RequestParam(required = false) String floorId,
                                         @RequestParam(required = false) String roomType,
                                         @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(spaceService.rooms(buildingId, floorId, roomType, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/rooms")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<Room> createRoom(@Valid @RequestBody RoomRequest request) {
        return ApiResponse.ok(spaceService.createRoom(request));
    }

    // ---------------------------------------------------------------- 工位与占用率

    @GetMapping("/workstations")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<Workstation>> workstations(
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String floorId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(spaceService.workstations(buildingId, floorId, status, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/workstations")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<Workstation> createWorkstation(@Valid @RequestBody WorkstationRequest request) {
        return ApiResponse.ok(spaceService.createWorkstation(request));
    }

    @PostMapping("/workstations/{workstationId}/assign")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<Workstation> assign(@PathVariable String workstationId,
                                           @Valid @RequestBody AssignRequest request) {
        return ApiResponse.ok(spaceService.assign(workstationId, request));
    }

    /**
     * 处理相关数据，入参依次为workstationId 入参。
     *
     * @param workstationId workstationId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/workstations/{workstationId}/release")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<Workstation> release(@PathVariable String workstationId) {
        return ApiResponse.ok(spaceService.release(workstationId));
    }

    /**
     * 处理相关数据，入参依次为buildingId 入参。
     *
     * @param buildingId buildingId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/occupancy")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<Occupancy> occupancy(@RequestParam(required = false) String buildingId) {
        return ApiResponse.ok(spaceService.occupancy(buildingId));
    }

    // ---------------------------------------------------------------- 会议室与预约

    @GetMapping("/meeting-rooms")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<MeetingRoom>> meetingRooms(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(bookingService.meetingRooms(keyword, buildingId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/meeting-rooms")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<MeetingRoom> createMeetingRoom(@Valid @RequestBody MeetingRoomRequest request) {
        return ApiResponse.ok(bookingService.createMeetingRoom(request));
    }

    @GetMapping("/bookings")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<BookingPage> bookings(@RequestParam(required = false) String roomId,
                                             @RequestParam(required = false) String date,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(bookingService.bookings(roomId, date, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为bookingId 入参。
     *
     * @param bookingId bookingId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/bookings/{bookingId}")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<Booking> booking(@PathVariable String bookingId) {
        return ApiResponse.ok(bookingService.bookingDetail(bookingId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/bookings")
    @RequirePermission({"eam:facility:book"})
    public ApiResponse<Booking> book(@Valid @RequestBody BookingRequest request) {
        return ApiResponse.ok(bookingService.book(request));
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    @RequirePermission({"eam:facility:book"})
    public ApiResponse<Booking> cancelBooking(@PathVariable String bookingId,
                                              @Valid @RequestBody(required = false) CancelRequest request) {
        return ApiResponse.ok(bookingService.cancel(bookingId, request));
    }

    // ---------------------------------------------------------------- 门禁

    @GetMapping("/access-rules")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<AccessRule>> accessRules(
            @RequestParam(required = false) String subjectId,
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(accessService.rules(subjectId, buildingId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/access-rules")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<AccessRule> createAccessRule(@Valid @RequestBody AccessRuleRequest request) {
        return ApiResponse.ok(accessService.createRule(request));
    }

    @GetMapping("/access-records")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<AccessRecordPage> accessRecords(
            @RequestParam(required = false) String subjectId,
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(accessService.records(subjectId, buildingId, result, page, size));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/access-records")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<AccessRecord> simulateAccess(@Valid @RequestBody AccessRequest request) {
        return ApiResponse.ok(accessService.simulate(request));
    }

    // ---------------------------------------------------------------- 访客

    @GetMapping("/visitors")
    @RequirePermission({"eam:visitor:read"})
    public ApiResponse<VisitorPage> visitors(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String date,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(visitorService.visitors(keyword, status, date, page, size));
    }

    /**
     * 处理相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/visitors/{visitorId}")
    @RequirePermission({"eam:visitor:read"})
    public ApiResponse<Visitor> visitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.visitor(visitorId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/visitors")
    @RequirePermission({"eam:visitor:write"})
    public ApiResponse<Visitor> createVisitor(@Valid @RequestBody VisitorRequest request) {
        return ApiResponse.ok(visitorService.create(request));
    }

    /**
     * 登记相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/visitors/{visitorId}/register")
    @RequirePermission({"eam:visitor:write"})
    public ApiResponse<Visitor> registerVisitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.register(visitorId));
    }

    @PostMapping("/visitors/{visitorId}/check-in")
    @RequirePermission({"eam:visitor:write"})
    public ApiResponse<Visitor> checkInVisitor(@PathVariable String visitorId,
                                               @Valid @RequestBody(required = false) CheckInRequest request) {
        return ApiResponse.ok(visitorService.checkIn(visitorId, request));
    }

    /**
     * 校验相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/visitors/{visitorId}/check-out")
    @RequirePermission({"eam:visitor:write"})
    public ApiResponse<Visitor> checkOutVisitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.checkOut(visitorId));
    }

    @PostMapping("/visitors/{visitorId}/cancel")
    @RequirePermission({"eam:visitor:write"})
    public ApiResponse<Visitor> cancelVisitor(@PathVariable String visitorId,
                                              @Valid @RequestBody(required = false) CancelRequest request) {
        return ApiResponse.ok(visitorService.cancel(visitorId, request));
    }

    // ---------------------------------------------------------------- 能耗

    @GetMapping("/energy-meters")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<EnergyMeter>> energyMeters(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String meterType,
            @RequestParam(required = false) String buildingId) {
        return ApiResponse.ok(energyService.meters(keyword, meterType, buildingId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/energy-meters")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<EnergyMeter> createEnergyMeter(@Valid @RequestBody EnergyMeterRequest request) {
        return ApiResponse.ok(energyService.createMeter(request));
    }

    @GetMapping("/energy-readings")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<EnergyReading>> energyReadings(
            @RequestParam(required = false) String meterId,
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(energyService.readings(meterId, period));
    }

    @PostMapping("/energy-readings")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<EnergyReading> createEnergyReading(
            @Valid @RequestBody EnergyReadingRequest request) {
        return ApiResponse.ok(energyService.read(request));
    }

    @GetMapping("/energy-allocations")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<List<EnergyAllocation>> energyAllocations(
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(energyService.allocations(period));
    }

    @PostMapping("/energy-allocations")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<EnergyAllocationResult> allocateEnergy(
            @Valid @RequestBody EnergyAllocationRequest request) {
        return ApiResponse.ok(energyService.allocate(request));
    }

    // ---------------------------------------------------------------- 物业工单

    @GetMapping("/work-orders")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<WorkOrderPage> workOrders(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String orderType,
                                                 @RequestParam(required = false) String buildingId,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(workOrderService.orders(keyword, status, orderType, buildingId,
                page, size));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/work-orders/{orderId}")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<WorkOrder> workOrder(@PathVariable String orderId) {
        return ApiResponse.ok(workOrderService.order(orderId));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/work-orders")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<WorkOrder> createWorkOrder(@Valid @RequestBody WorkOrderRequest request) {
        return ApiResponse.ok(workOrderService.create(request));
    }

    @PostMapping("/work-orders/{orderId}/accept")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<WorkOrder> acceptWorkOrder(@PathVariable String orderId,
                                                  @Valid @RequestBody(required = false)
                                                  AcceptRequest request) {
        return ApiResponse.ok(workOrderService.accept(orderId, request));
    }

    /**
     * 启动订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @PostMapping("/work-orders/{orderId}/start")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<WorkOrder> startWorkOrder(@PathVariable String orderId) {
        return ApiResponse.ok(workOrderService.start(orderId));
    }

    @PostMapping("/work-orders/{orderId}/complete")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<WorkOrder> completeWorkOrder(@PathVariable String orderId,
                                                    @Valid @RequestBody CompleteRequest request) {
        return ApiResponse.ok(workOrderService.complete(orderId, request));
    }

    @PostMapping("/work-orders/{orderId}/close")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<WorkOrder> closeWorkOrder(@PathVariable String orderId,
                                                 @Valid @RequestBody(required = false)
                                                 CloseRequest request) {
        return ApiResponse.ok(workOrderService.close(orderId, request));
    }

    @PostMapping("/work-orders/{orderId}/cancel")
    @RequirePermission({"eam:facility:write"})
    public ApiResponse<WorkOrder> cancelWorkOrder(@PathVariable String orderId,
                                                  @Valid @RequestBody(required = false)
                                                  CancelRequest request) {
        return ApiResponse.ok(workOrderService.cancel(orderId, request));
    }

    // ---------------------------------------------------------------- 总览与元数据

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    @GetMapping("/overview")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<FacilityOverview> overview(@RequestParam(required = false) String period) {
        return ApiResponse.ok(overviewService.overview(period));
    }

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    @GetMapping("/meta")
    @RequirePermission({"eam:facility:read"})
    public ApiResponse<FacilityMeta> meta() {
        return ApiResponse.ok(new FacilityMeta(
                List.of(option("OFFICE", "办公区"), option("MEETING", "会议区"),
                        option("PANTRY", "茶水间"), option("SERVER", "机房"),
                        option("STORAGE", "库房")),
                List.of(option("FIXED", "固定工位"), option("FLEX", "弹性工位"),
                        option("HOT_DESK", "热桌工位")),
                List.of(option("VACANT", "空置"), option("OCCUPIED", "在用"),
                        option("RESERVED", "预留"), option("MAINTENANCE", "维护中")),
                List.of(option("BOOKED", "已预约"), option("CANCELLED", "已取消"),
                        option("FINISHED", "已结束")),
                List.of(option("PENDING", "待登记"), option("REGISTERED", "已登记"),
                        option("CHECKED_IN", "已放行"), option("CHECKED_OUT", "已离场"),
                        option("CANCELLED", "已取消")),
                List.of(option("ALLOWED", "放行"), option("DENIED", "拒绝")),
                List.of(option("ELECTRICITY", "电"), option("WATER", "水"),
                        option("GAS", "燃气")),
                List.of(option("AREA", "按面积分摊"), option("HEADCOUNT", "按在岗人数分摊")),
                List.of(option("REPAIR", "报修"), option("CLEANING", "保洁"),
                        option("SECURITY", "安保")),
                List.of(option("SUBMITTED", "待受理"), option("ACCEPTED", "已受理"),
                        option("IN_PROGRESS", "处理中"), option("COMPLETED", "已完工"),
                        option("CLOSED", "已闭环"), option("CANCELLED", "已取消")),
                List.of(option("LOW", "低"), option("NORMAL", "普通"), option("HIGH", "高"),
                        option("URGENT", "紧急"))));
    }

    private static Option option(String code, String name) {
        return new Option(code, name);
    }
}
