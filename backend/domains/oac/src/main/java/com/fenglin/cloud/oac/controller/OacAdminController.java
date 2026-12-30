package com.fenglin.cloud.oac.controller;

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
import com.fenglin.cloud.oac.dto.OacAdminDtos.AccessPass;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AccessPassRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminExpense;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminExpenseClaim;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminExpenseRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminMetaOptions;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.CheckOutRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ClaimCreateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ClaimSubmitRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormAssignment;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormAssignmentRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormRoom;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormRoomRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Driver;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DriverSaveRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealMenu;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealMenuRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealOrder;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealOrderRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.MealSubsidy;
import com.fenglin.cloud.oac.dto.OacAdminDtos.RejectRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ServiceCatalog;
import com.fenglin.cloud.oac.dto.OacAdminDtos.ServiceCatalogRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SubsidyGenerateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SubsidyGenerateResult;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyCreateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyIssue;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyIssueRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyItem;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyItemRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.SupplyRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Ticket;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketAcceptRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketCompleteRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketCreateRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketDetail;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketLog;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TicketProcessRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TripDispatchRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TripRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TripReturnRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Vehicle;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VehicleSaveRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VehicleTrip;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Visitor;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VisitorCheckInRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VisitorRequest;
import com.fenglin.cloud.oac.service.OacAdminAssetService;
import com.fenglin.cloud.oac.service.OacAdminDormService;
import com.fenglin.cloud.oac.service.OacAdminExpenseService;
import com.fenglin.cloud.oac.service.OacAdminMealService;
import com.fenglin.cloud.oac.service.OacAdminMetaService;
import com.fenglin.cloud.oac.service.OacAdminSupplyService;
import com.fenglin.cloud.oac.service.OacAdminTicketService;
import com.fenglin.cloud.oac.service.OacAdminVehicleService;
import com.fenglin.cloud.oac.service.OacAdminVisitorService;

/**
 * 丰麟云协同·行政服务（FL-OAC-03）对外接口，契约见 ecosystem/contracts/openapi/oac.yaml。
 * 权限点：oac:admin:read（查询）、oac:admin:write（提交与办理）、oac:admin:approve（审批）。
 */
@Tag(name = "协同办公 · OacAdmin")
@RestController
@RequestMapping({"/api/v1/oac/admin", "/api/oac/admin"})
public class OacAdminController {

    private final OacAdminMetaService metaService;
    private final OacAdminVehicleService vehicleService;
    private final OacAdminVisitorService visitorService;
    private final OacAdminSupplyService supplyService;
    private final OacAdminMealService mealService;
    private final OacAdminDormService dormService;
    private final OacAdminExpenseService expenseService;
    private final OacAdminTicketService ticketService;
    private final OacAdminAssetService assetService;

    public OacAdminController(OacAdminMetaService metaService,
                              OacAdminVehicleService vehicleService,
                              OacAdminVisitorService visitorService,
                              OacAdminSupplyService supplyService,
                              OacAdminMealService mealService,
                              OacAdminDormService dormService,
                              OacAdminExpenseService expenseService,
                              OacAdminTicketService ticketService,
                              OacAdminAssetService assetService) {
        this.metaService = metaService;
        this.vehicleService = vehicleService;
        this.visitorService = visitorService;
        this.supplyService = supplyService;
        this.mealService = mealService;
        this.dormService = dormService;
        this.expenseService = expenseService;
        this.ticketService = ticketService;
        this.assetService = assetService;
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/meta/options")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminMetaOptions> metaOptions() {
        return ApiResponse.ok(metaService.metaOptions());
    }

    // ---------------------------------------------------------------- 用车

    @GetMapping("/vehicles")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<Vehicle>> vehicles(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(vehicleService.vehicles(status, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/vehicles")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Vehicle> createVehicle(@Valid @RequestBody VehicleSaveRequest request) {
        return ApiResponse.ok(vehicleService.createVehicle(request));
    }

    @GetMapping("/drivers")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<Driver>> drivers(@RequestParam(required = false) String status,
                                             @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(vehicleService.drivers(status, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/drivers")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Driver> createDriver(@Valid @RequestBody DriverSaveRequest request) {
        return ApiResponse.ok(vehicleService.createDriver(request));
    }

    @GetMapping("/vehicle-requests")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminPage<VehicleTrip>> vehicleRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String applicantId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(vehicleService.trips(status, applicantId, keyword, page, size));
    }

    /**
     * 创建请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @PostMapping("/vehicle-requests")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<VehicleTrip> createVehicleRequest(@Valid @RequestBody TripRequest request) {
        return ApiResponse.ok(vehicleService.createTrip(request));
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @GetMapping("/vehicle-requests/{requestId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<VehicleTrip> vehicleRequest(@PathVariable String requestId) {
        return ApiResponse.ok(vehicleService.trip(requestId));
    }

    /**
     * 审批通过请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @PostMapping("/vehicle-requests/{requestId}/approve")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<VehicleTrip> approveVehicleRequest(@PathVariable String requestId) {
        return ApiResponse.ok(vehicleService.approveTrip(requestId));
    }

    @PostMapping("/vehicle-requests/{requestId}/reject")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<VehicleTrip> rejectVehicleRequest(@PathVariable String requestId,
                                                         @Valid @RequestBody RejectRequest request) {
        return ApiResponse.ok(vehicleService.rejectTrip(requestId, request));
    }

    @PostMapping("/vehicle-requests/{requestId}/dispatch")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<VehicleTrip> dispatchVehicleRequest(@PathVariable String requestId,
                                                           @Valid @RequestBody TripDispatchRequest request) {
        return ApiResponse.ok(vehicleService.dispatchTrip(requestId, request));
    }

    @PostMapping("/vehicle-requests/{requestId}/return")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<VehicleTrip> returnVehicleRequest(@PathVariable String requestId,
                                                         @Valid @RequestBody TripReturnRequest request) {
        return ApiResponse.ok(vehicleService.returnTrip(requestId, request));
    }

    /**
     * 取消请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @PostMapping("/vehicle-requests/{requestId}/cancel")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<VehicleTrip> cancelVehicleRequest(@PathVariable String requestId) {
        return ApiResponse.ok(vehicleService.cancelTrip(requestId));
    }

    // ---------------------------------------------------------------- 访客与门禁

    @GetMapping("/visitors")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminPage<Visitor>> visitors(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String page,
                                                    @RequestParam(required = false) String size) {
        return ApiResponse.ok(visitorService.visitors(status, keyword, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/visitors")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Visitor> createVisitor(@Valid @RequestBody VisitorRequest request) {
        return ApiResponse.ok(visitorService.createVisitor(request));
    }

    /**
     * 处理相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/visitors/{visitorId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<Visitor> visitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.visitor(visitorId));
    }

    /**
     * 审批通过相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/visitors/{visitorId}/approve")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<Visitor> approveVisitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.approveVisitor(visitorId));
    }

    @PostMapping("/visitors/{visitorId}/reject")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<Visitor> rejectVisitor(@PathVariable String visitorId,
                                              @Valid @RequestBody RejectRequest request) {
        return ApiResponse.ok(visitorService.rejectVisitor(visitorId, request));
    }

    @PostMapping("/visitors/{visitorId}/check-in")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Visitor> checkInVisitor(@PathVariable String visitorId,
                                               @Valid @RequestBody(required = false)
                                               VisitorCheckInRequest request) {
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
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Visitor> checkOutVisitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.checkOut(visitorId));
    }

    /**
     * 取消相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/visitors/{visitorId}/cancel")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Visitor> cancelVisitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.cancelVisitor(visitorId));
    }

    @GetMapping("/access-passes")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<AccessPass>> accessPasses(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String visitorId) {
        return ApiResponse.ok(visitorService.passes(status, visitorId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/access-passes")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<AccessPass> createAccessPass(@Valid @RequestBody AccessPassRequest request) {
        return ApiResponse.ok(visitorService.createPass(request));
    }

    /**
     * 撤销相关数据，入参依次为passId 入参。
     *
     * @param passId passId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/access-passes/{passId}/revoke")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<AccessPass> revokeAccessPass(@PathVariable String passId) {
        return ApiResponse.ok(visitorService.revokePass(passId));
    }

    // ---------------------------------------------------------------- 办公用品

    @GetMapping("/supply-items")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<SupplyItem>> supplyItems(@RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(supplyService.items(status, keyword));
    }

    /**
     * 创建项目，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 项目
     */
    @PostMapping("/supply-items")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<SupplyItem> createSupplyItem(@Valid @RequestBody SupplyItemRequest request) {
        return ApiResponse.ok(supplyService.createItem(request));
    }

    @GetMapping("/supply-requests")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminPage<SupplyRequest>> supplyRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String requesterId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(supplyService.requests(status, requesterId, keyword, page, size));
    }

    /**
     * 创建请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @PostMapping("/supply-requests")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<SupplyRequest> createSupplyRequest(@Valid @RequestBody SupplyCreateRequest request) {
        return ApiResponse.ok(supplyService.createRequest(request));
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @GetMapping("/supply-requests/{requestId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<SupplyRequest> supplyRequest(@PathVariable String requestId) {
        return ApiResponse.ok(supplyService.request(requestId));
    }

    /**
     * 审批通过请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @PostMapping("/supply-requests/{requestId}/approve")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<SupplyRequest> approveSupplyRequest(@PathVariable String requestId) {
        return ApiResponse.ok(supplyService.approveRequest(requestId));
    }

    @PostMapping("/supply-requests/{requestId}/reject")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<SupplyRequest> rejectSupplyRequest(@PathVariable String requestId,
                                                          @Valid @RequestBody RejectRequest request) {
        return ApiResponse.ok(supplyService.rejectRequest(requestId, request));
    }

    @PostMapping("/supply-requests/{requestId}/issue")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<SupplyRequest> issueSupplyRequest(@PathVariable String requestId,
                                                         @Valid @RequestBody(required = false)
                                                         SupplyIssueRequest request) {
        return ApiResponse.ok(supplyService.issueRequest(requestId, request));
    }

    /**
     * 取消请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @PostMapping("/supply-requests/{requestId}/cancel")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<SupplyRequest> cancelSupplyRequest(@PathVariable String requestId) {
        return ApiResponse.ok(supplyService.cancelRequest(requestId));
    }

    @GetMapping("/supply-issues")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<SupplyIssue>> supplyIssues(
            @RequestParam(required = false) String requestId) {
        return ApiResponse.ok(supplyService.issues(requestId));
    }

    // ---------------------------------------------------------------- 食堂订餐与餐补

    @GetMapping("/meal-menus")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<MealMenu>> mealMenus(@RequestParam(required = false) String date,
                                                 @RequestParam(required = false) String mealType) {
        return ApiResponse.ok(mealService.menus(date, mealType));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/meal-menus")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<MealMenu> createMealMenu(@Valid @RequestBody MealMenuRequest request) {
        return ApiResponse.ok(mealService.createMenu(request));
    }

    @GetMapping("/meal-orders")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminPage<MealOrder>> mealOrders(
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String mealType,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(mealService.orders(date, mealType, userId, page, size));
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @PostMapping("/meal-orders")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<MealOrder> createMealOrder(@Valid @RequestBody MealOrderRequest request) {
        return ApiResponse.ok(mealService.createOrder(request));
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @GetMapping("/meal-orders/{orderId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<MealOrder> mealOrder(@PathVariable String orderId) {
        return ApiResponse.ok(mealService.order(orderId));
    }

    /**
     * 取消订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    @PostMapping("/meal-orders/{orderId}/cancel")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<MealOrder> cancelMealOrder(@PathVariable String orderId) {
        return ApiResponse.ok(mealService.cancelOrder(orderId));
    }

    @GetMapping("/meal-subsidies")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<MealSubsidy>> mealSubsidies(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String userId) {
        return ApiResponse.ok(mealService.subsidies(period, userId));
    }

    @PostMapping("/meal-subsidies/generate")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<SubsidyGenerateResult> generateMealSubsidies(
            @Valid @RequestBody SubsidyGenerateRequest request) {
        return ApiResponse.ok(mealService.generateSubsidies(request));
    }

    /**
     * 处理相关数据，入参依次为subsidyId 入参。
     *
     * @param subsidyId subsidyId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/meal-subsidies/{subsidyId}/issue")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<MealSubsidy> issueMealSubsidy(@PathVariable String subsidyId) {
        return ApiResponse.ok(mealService.issueSubsidy(subsidyId));
    }

    // ---------------------------------------------------------------- 宿舍

    @GetMapping("/dorm-rooms")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<DormRoom>> dormRooms(@RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(dormService.rooms(status, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/dorm-rooms")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<DormRoom> createDormRoom(@Valid @RequestBody DormRoomRequest request) {
        return ApiResponse.ok(dormService.createRoom(request));
    }

    @GetMapping("/dorm-assignments")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminPage<DormAssignment>> dormAssignments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String roomId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(dormService.assignments(status, employeeId, roomId, page, size));
    }

    @PostMapping("/dorm-assignments")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<DormAssignment> createDormAssignment(
            @Valid @RequestBody DormAssignmentRequest request) {
        return ApiResponse.ok(dormService.assign(request));
    }

    @PostMapping("/dorm-assignments/{assignmentId}/check-out")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<DormAssignment> checkOutDormAssignment(
            @PathVariable String assignmentId,
            @Valid @RequestBody(required = false) CheckOutRequest request) {
        return ApiResponse.ok(dormService.checkOut(assignmentId, request));
    }

    // ---------------------------------------------------------------- 行政费用

    @GetMapping("/expenses")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminPage<AdminExpense>> expenses(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(expenseService.expenses(status, category, page, size));
    }

    /**
     * 创建报销，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 报销
     */
    @PostMapping("/expenses")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<AdminExpense> createExpense(@Valid @RequestBody AdminExpenseRequest request) {
        return ApiResponse.ok(expenseService.createExpense(request));
    }

    /**
     * 处理报销，入参依次为报销。
     *
     * @param expenseId 报销
     *
     * @return 报销
     */
    @GetMapping("/expenses/{expenseId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminExpense> expense(@PathVariable String expenseId) {
        return ApiResponse.ok(expenseService.expense(expenseId));
    }

    /**
     * 提交报销，入参依次为报销。
     *
     * @param expenseId 报销
     *
     * @return 报销
     */
    @PostMapping("/expenses/{expenseId}/submit")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<AdminExpense> submitExpense(@PathVariable String expenseId) {
        return ApiResponse.ok(expenseService.submitExpense(expenseId));
    }

    /**
     * 审批通过报销，入参依次为报销。
     *
     * @param expenseId 报销
     *
     * @return 报销
     */
    @PostMapping("/expenses/{expenseId}/approve")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<AdminExpense> approveExpense(@PathVariable String expenseId) {
        return ApiResponse.ok(expenseService.approveExpense(expenseId));
    }

    @PostMapping("/expenses/{expenseId}/reject")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<AdminExpense> rejectExpense(@PathVariable String expenseId,
                                                   @Valid @RequestBody RejectRequest request) {
        return ApiResponse.ok(expenseService.rejectExpense(expenseId, request));
    }

    @GetMapping("/expense-claims")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<AdminExpenseClaim>> expenseClaims(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(expenseService.claims(period, status));
    }

    /**
     * 处理报销，入参依次为claimId 入参。
     *
     * @param claimId claimId 入参
     *
     * @return 报销
     */
    @GetMapping("/expense-claims/{claimId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminExpenseClaim> expenseClaim(@PathVariable String claimId) {
        return ApiResponse.ok(expenseService.claim(claimId));
    }

    @PostMapping("/expense-claims")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<AdminExpenseClaim> createExpenseClaim(
            @Valid @RequestBody ClaimCreateRequest request) {
        return ApiResponse.ok(expenseService.createClaim(request));
    }

    @PostMapping("/expense-claims/{claimId}/submit")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<AdminExpenseClaim> submitExpenseClaim(@PathVariable String claimId,
                                                             @Valid @RequestBody ClaimSubmitRequest request) {
        return ApiResponse.ok(expenseService.submitClaim(claimId, request));
    }

    // ---------------------------------------------------------------- 行政服务台

    @GetMapping("/service-catalogs")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<ServiceCatalog>> serviceCatalogs(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(ticketService.catalogs(category, status));
    }

    @PostMapping("/service-catalogs")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<ServiceCatalog> createServiceCatalog(
            @Valid @RequestBody ServiceCatalogRequest request) {
        return ApiResponse.ok(ticketService.createCatalog(request));
    }

    @GetMapping("/tickets")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminPage<Ticket>> tickets(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String assigneeId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(ticketService.tickets(status, priority, assigneeId, keyword, page,
                size));
    }

    /**
     * 创建工单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 工单
     */
    @PostMapping("/tickets")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Ticket> createTicket(@Valid @RequestBody TicketCreateRequest request) {
        return ApiResponse.ok(ticketService.createTicket(request));
    }

    /**
     * 处理工单，入参依次为工单。
     *
     * @param ticketId 工单
     *
     * @return 工单
     */
    @GetMapping("/tickets/{ticketId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<TicketDetail> ticket(@PathVariable String ticketId) {
        return ApiResponse.ok(ticketService.detail(ticketId));
    }

    /**
     * 处理工单，入参依次为工单。
     *
     * @param ticketId 工单
     *
     * @return 工单
     */
    @GetMapping("/tickets/{ticketId}/logs")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<TicketLog>> ticketLogs(@PathVariable String ticketId) {
        return ApiResponse.ok(ticketService.logs(ticketId));
    }

    @PostMapping("/tickets/{ticketId}/accept")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Ticket> acceptTicket(@PathVariable String ticketId,
                                            @Valid @RequestBody(required = false)
                                            TicketAcceptRequest request) {
        return ApiResponse.ok(ticketService.accept(ticketId, request));
    }

    @PostMapping("/tickets/{ticketId}/process")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Ticket> processTicket(@PathVariable String ticketId,
                                             @Valid @RequestBody(required = false)
                                             TicketProcessRequest request) {
        return ApiResponse.ok(ticketService.process(ticketId, request));
    }

    @PostMapping("/tickets/{ticketId}/complete")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Ticket> completeTicket(@PathVariable String ticketId,
                                              @Valid @RequestBody TicketCompleteRequest request) {
        return ApiResponse.ok(ticketService.complete(ticketId, request));
    }

    @PostMapping("/asset-issues")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<OacAdminAssetService.AssetIssue> issueAsset(
            @Valid @RequestBody OacAdminAssetService.AssetIssueRequest request) {
        return ApiResponse.ok(assetService.issue(request));
    }

    @GetMapping("/asset-issues")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<List<OacAdminAssetService.AssetIssue>> assetIssues() {
        return ApiResponse.ok(assetService.list());
    }

    @PostMapping("/tickets/{ticketId}/cancel")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Ticket> cancelTicket(@PathVariable String ticketId,
                                            @Valid @RequestBody(required = false)
                                            TicketProcessRequest request) {
        return ApiResponse.ok(ticketService.cancel(ticketId, request));
    }
}
