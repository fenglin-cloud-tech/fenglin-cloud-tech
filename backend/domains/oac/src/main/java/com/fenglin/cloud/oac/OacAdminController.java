package com.fenglin.cloud.oac;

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
import com.fenglin.cloud.oac.OacAdminDtos.AccessPass;
import com.fenglin.cloud.oac.OacAdminDtos.AccessPassRequest;
import com.fenglin.cloud.oac.OacAdminDtos.AdminExpense;
import com.fenglin.cloud.oac.OacAdminDtos.AdminExpenseClaim;
import com.fenglin.cloud.oac.OacAdminDtos.AdminExpenseRequest;
import com.fenglin.cloud.oac.OacAdminDtos.AdminMetaOptions;
import com.fenglin.cloud.oac.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.OacAdminDtos.CheckOutRequest;
import com.fenglin.cloud.oac.OacAdminDtos.ClaimCreateRequest;
import com.fenglin.cloud.oac.OacAdminDtos.ClaimSubmitRequest;
import com.fenglin.cloud.oac.OacAdminDtos.DormAssignment;
import com.fenglin.cloud.oac.OacAdminDtos.DormAssignmentRequest;
import com.fenglin.cloud.oac.OacAdminDtos.DormRoom;
import com.fenglin.cloud.oac.OacAdminDtos.DormRoomRequest;
import com.fenglin.cloud.oac.OacAdminDtos.Driver;
import com.fenglin.cloud.oac.OacAdminDtos.DriverSaveRequest;
import com.fenglin.cloud.oac.OacAdminDtos.MealMenu;
import com.fenglin.cloud.oac.OacAdminDtos.MealMenuRequest;
import com.fenglin.cloud.oac.OacAdminDtos.MealOrder;
import com.fenglin.cloud.oac.OacAdminDtos.MealOrderRequest;
import com.fenglin.cloud.oac.OacAdminDtos.MealSubsidy;
import com.fenglin.cloud.oac.OacAdminDtos.RejectRequest;
import com.fenglin.cloud.oac.OacAdminDtos.ServiceCatalog;
import com.fenglin.cloud.oac.OacAdminDtos.ServiceCatalogRequest;
import com.fenglin.cloud.oac.OacAdminDtos.SubsidyGenerateRequest;
import com.fenglin.cloud.oac.OacAdminDtos.SubsidyGenerateResult;
import com.fenglin.cloud.oac.OacAdminDtos.SupplyCreateRequest;
import com.fenglin.cloud.oac.OacAdminDtos.SupplyIssue;
import com.fenglin.cloud.oac.OacAdminDtos.SupplyIssueRequest;
import com.fenglin.cloud.oac.OacAdminDtos.SupplyItem;
import com.fenglin.cloud.oac.OacAdminDtos.SupplyItemRequest;
import com.fenglin.cloud.oac.OacAdminDtos.SupplyRequest;
import com.fenglin.cloud.oac.OacAdminDtos.Ticket;
import com.fenglin.cloud.oac.OacAdminDtos.TicketAcceptRequest;
import com.fenglin.cloud.oac.OacAdminDtos.TicketCompleteRequest;
import com.fenglin.cloud.oac.OacAdminDtos.TicketCreateRequest;
import com.fenglin.cloud.oac.OacAdminDtos.TicketDetail;
import com.fenglin.cloud.oac.OacAdminDtos.TicketLog;
import com.fenglin.cloud.oac.OacAdminDtos.TicketProcessRequest;
import com.fenglin.cloud.oac.OacAdminDtos.TripDispatchRequest;
import com.fenglin.cloud.oac.OacAdminDtos.TripRequest;
import com.fenglin.cloud.oac.OacAdminDtos.TripReturnRequest;
import com.fenglin.cloud.oac.OacAdminDtos.Vehicle;
import com.fenglin.cloud.oac.OacAdminDtos.VehicleSaveRequest;
import com.fenglin.cloud.oac.OacAdminDtos.VehicleTrip;
import com.fenglin.cloud.oac.OacAdminDtos.Visitor;
import com.fenglin.cloud.oac.OacAdminDtos.VisitorCheckInRequest;
import com.fenglin.cloud.oac.OacAdminDtos.VisitorRequest;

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

    @PostMapping("/vehicle-requests")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<VehicleTrip> createVehicleRequest(@Valid @RequestBody TripRequest request) {
        return ApiResponse.ok(vehicleService.createTrip(request));
    }

    @GetMapping("/vehicle-requests/{requestId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<VehicleTrip> vehicleRequest(@PathVariable String requestId) {
        return ApiResponse.ok(vehicleService.trip(requestId));
    }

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

    @PostMapping("/visitors")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Visitor> createVisitor(@Valid @RequestBody VisitorRequest request) {
        return ApiResponse.ok(visitorService.createVisitor(request));
    }

    @GetMapping("/visitors/{visitorId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<Visitor> visitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.visitor(visitorId));
    }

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

    @PostMapping("/visitors/{visitorId}/check-out")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Visitor> checkOutVisitor(@PathVariable String visitorId) {
        return ApiResponse.ok(visitorService.checkOut(visitorId));
    }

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

    @PostMapping("/access-passes")
    @RequirePermission({"oac:admin:approve"})
    public ApiResponse<AccessPass> createAccessPass(@Valid @RequestBody AccessPassRequest request) {
        return ApiResponse.ok(visitorService.createPass(request));
    }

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

    @PostMapping("/supply-requests")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<SupplyRequest> createSupplyRequest(@Valid @RequestBody SupplyCreateRequest request) {
        return ApiResponse.ok(supplyService.createRequest(request));
    }

    @GetMapping("/supply-requests/{requestId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<SupplyRequest> supplyRequest(@PathVariable String requestId) {
        return ApiResponse.ok(supplyService.request(requestId));
    }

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

    @PostMapping("/meal-orders")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<MealOrder> createMealOrder(@Valid @RequestBody MealOrderRequest request) {
        return ApiResponse.ok(mealService.createOrder(request));
    }

    @GetMapping("/meal-orders/{orderId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<MealOrder> mealOrder(@PathVariable String orderId) {
        return ApiResponse.ok(mealService.order(orderId));
    }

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

    @PostMapping("/expenses")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<AdminExpense> createExpense(@Valid @RequestBody AdminExpenseRequest request) {
        return ApiResponse.ok(expenseService.createExpense(request));
    }

    @GetMapping("/expenses/{expenseId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<AdminExpense> expense(@PathVariable String expenseId) {
        return ApiResponse.ok(expenseService.expense(expenseId));
    }

    @PostMapping("/expenses/{expenseId}/submit")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<AdminExpense> submitExpense(@PathVariable String expenseId) {
        return ApiResponse.ok(expenseService.submitExpense(expenseId));
    }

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

    @PostMapping("/tickets")
    @RequirePermission({"oac:admin:write"})
    public ApiResponse<Ticket> createTicket(@Valid @RequestBody TicketCreateRequest request) {
        return ApiResponse.ok(ticketService.createTicket(request));
    }

    @GetMapping("/tickets/{ticketId}")
    @RequirePermission({"oac:admin:read"})
    public ApiResponse<TicketDetail> ticket(@PathVariable String ticketId) {
        return ApiResponse.ok(ticketService.detail(ticketId));
    }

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
