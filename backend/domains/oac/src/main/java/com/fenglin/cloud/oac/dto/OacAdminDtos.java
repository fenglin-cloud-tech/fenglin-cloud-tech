package com.fenglin.cloud.oac.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

import com.fenglin.cloud.oac.dto.OacDtos.Option;

/**
 * 协同办公行政服务（FL-OAC-03）接口出参/入参：
 * 与 ecosystem/contracts/openapi/oac.yaml 的 admin 部分 schema 一一对应。
 */
public final class OacAdminDtos {

    private OacAdminDtos() {
    }

    /** 行政服务通用分页结果，statusCounts 为当前租户全量状态分布。 */
    public record AdminPage<T>(List<T> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    /**
     * 管理端元数据记录，作为协同办公域内部传递的数据载体。
     */
    public record AdminMetaOptions(List<Option> vehicleStatuses, List<Option> driverStatuses,
                                   List<Option> vehicleRequestStatuses,
                                   List<Option> visitorStatuses,
                                   List<Option> accessPassStatuses,
                                   List<Option> supplyRequestStatuses, List<Option> mealTypes,
                                   List<Option> mealOrderStatuses, List<Option> subsidyStatuses,
                                   List<Option> dormRoomStatuses, List<Option> dormGenders,
                                   List<Option> dormAssignmentStatuses,
                                   List<Option> expenseCategories, List<Option> expenseStatuses,
                                   List<Option> claimStatuses, List<Option> catalogCategories,
                                   List<Option> ticketStatuses, List<Option> ticketPriorities) {
    }

    // ---------------------------------------------------------------- 用车

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Vehicle(String id, String plateNo, String model, int seats, String status,
                          String statusLabel, String remark, String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record VehicleSaveRequest(@NotBlank String plateNo, String model, Integer seats, String status,
                                     String remark) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Driver(String id, String name, String phone, String licenseNo,
                         String licenseType, String status, String statusLabel,
                         String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record DriverSaveRequest(@NotBlank String name, String phone, @NotBlank String licenseNo,
                                    String licenseType, String status) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record VehicleTrip(String id, String requestNo, String applicantId,
                              String applicantName, String departmentId, String purpose,
                              String origin, String destination, int passengerCount,
                              String startTime, String endTime, String status,
                              String statusLabel, String approverId, String approverName,
                              String approvedAt, String rejectReason, String vehicleId,
                              String vehiclePlate, String driverId, String driverName,
                              BigDecimal startMileage, BigDecimal endMileage, BigDecimal distance,
                              String dispatchedAt, String returnedAt, String createdAt,
                              String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record TripRequest(@NotBlank String purpose, String origin, @NotBlank String destination,
                              Integer passengerCount, String startTime, String endTime,
                              String departmentId) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record TripDispatchRequest(String vehicleId, String driverId,
                                      BigDecimal startMileage) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record TripReturnRequest(BigDecimal endMileage, String remark) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record RejectRequest(String reason) {
    }

    // ---------------------------------------------------------------- 访客与门禁

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record Visitor(String id, String visitNo, String visitorName, String company,
                          String phone, String hostId, String hostName, String purpose,
                          String visitStart, String visitEnd, String status, String statusLabel,
                          String eamVisitId, String approverId, String approverName,
                          String approvedAt, String rejectReason, String checkedInAt,
                          String checkedOutAt, String remark, String createdAt,
                          String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record VisitorRequest(@NotBlank String visitorName, String company, String phone, @NotBlank String hostId,
                                 String hostName, String purpose, String visitStart,
                                 String visitEnd, String eamVisitId, String remark) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record VisitorCheckInRequest(String eamAccessId, String gateId, String remark) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record AccessPass(String id, String visitorId, String visitorName, String passNo,
                             String gateId, String area, String validFrom, String validTo,
                             String status, String statusLabel, String eamAccessId,
                             String issuedBy, String issuedByName, String issuedAt,
                             String revokedBy, String revokedAt, String remark) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record AccessPassRequest(@NotBlank String visitorId, @NotBlank String gateId, String area,
                                    String validFrom, String validTo, String eamAccessId,
                                    String remark) {
    }

    // ---------------------------------------------------------------- 办公用品

    /**
     * 项目记录，作为协同办公域内部传递的数据载体。
     */
    public record SupplyItem(String id, String code, String name, String category, String unit,
                             BigDecimal unitPrice, String scmMaterialCode, int safetyStock,
                             String status, String updatedAt) {
    }

    /**
     * 项目请求体，字段与契约 schema 一一对应。
     */
    public record SupplyItemRequest(@NotBlank String code, @NotBlank String name, String category,
                                    @NotBlank String unit, BigDecimal unitPrice, String scmMaterialCode,
                                    Integer safetyStock, String status) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record SupplyLine(String id, String itemId, String itemCode, String itemName,
                             String unit, int quantity, int issuedQuantity, BigDecimal unitPrice,
                             BigDecimal amount, String warehouseId, String scmStockRef) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record SupplyRequest(String id, String requestNo, String requesterId,
                                String requesterName, String departmentId, String purpose,
                                String status, String statusLabel, int totalQuantity,
                                BigDecimal totalAmount, String approverId, String approverName,
                                String approvedAt, String rejectReason, String issuedAt,
                                String warehouseId, String createdAt, String updatedAt,
                                List<SupplyLine> lines, SupplyIssue issue) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record SupplyLineRequest(String itemId, Integer quantity, String warehouseId,
                                    String scmStockRef) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record SupplyCreateRequest(String departmentId, String purpose, String warehouseId,
                                      List<SupplyLineRequest> lines) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record SupplyIssue(String id, String issueNo, String requestId, String requestNo,
                              String warehouseId, int totalQuantity, BigDecimal amount,
                              String status, String issuedBy, String issuedByName,
                              String issuedAt, String remark) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record SupplyIssueRequest(String warehouseId, String remark) {
    }

    // ---------------------------------------------------------------- 食堂订餐与餐补

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record MealMenu(String id, String menuDate, String mealType, String mealTypeLabel,
                           String items, BigDecimal price, String cutoffTime, String status,
                           String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record MealMenuRequest(String menuDate, String mealType, @NotBlank String items,
                                  BigDecimal price, @NotBlank String cutoffTime, String status) {
    }

    /**
     * 订单记录，作为协同办公域内部传递的数据载体。
     */
    public record MealOrder(String id, String orderNo, String menuId, String menuDate,
                            String mealType, String mealTypeLabel, String userId,
                            String userName, String departmentId, int quantity,
                            BigDecimal unitPrice, BigDecimal amount, BigDecimal subsidyAmount,
                            String status, String statusLabel, String remark, String createdAt,
                            String updatedAt) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record MealOrderRequest(@NotBlank String menuId, Integer quantity, String remark) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record MealSubsidy(String id, String period, String userId, String userName,
                              String departmentId, int orderCount, int mealCount,
                              BigDecimal amount, String status, String statusLabel,
                              String generatedAt, String issuedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record SubsidyGenerateRequest(String period) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record SubsidyGenerateResult(String period, int generated, BigDecimal totalAmount,
                                        List<MealSubsidy> items) {
    }

    // ---------------------------------------------------------------- 宿舍

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record DormRoom(String id, String building, String roomNo, int capacity, int occupied,
                           String gender, String genderLabel, String status,
                           String statusLabel, String remark, String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record DormRoomRequest(@NotBlank String building, @NotBlank String roomNo, Integer capacity,
                                  String gender, String status, String remark) {
    }

    /**
     * 协同办公记录，作为协同办公域内部传递的数据载体。
     */
    public record DormAssignment(String id, String roomId, String building, String roomNo,
                                 String bedNo, String employeeId, String employeeName,
                                 String departmentId, String checkInDate, String checkOutDate,
                                 String status, String statusLabel, String remark,
                                 String createdAt, String updatedAt) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record DormAssignmentRequest(@NotBlank String roomId, @NotBlank String employeeId, String employeeName,
                                        String departmentId, String bedNo, String checkInDate,
                                        String remark) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record CheckOutRequest(String checkOutDate, String remark) {
    }

    // ---------------------------------------------------------------- 行政费用

    /**
     * 管理端报销记录，作为协同办公域内部传递的数据载体。
     */
    public record AdminExpense(String id, String expenseNo, String category,
                               String categoryLabel, String title, BigDecimal amount,
                               String occurredOn, String departmentId, String applicantId,
                               String applicantName, String status, String statusLabel,
                               String description, String approverId, String approverName,
                               String approvedAt, String rejectReason, String claimId,
                               String submittedAt, String createdAt, String updatedAt) {
    }

    /**
     * 管理端报销请求体，字段与契约 schema 一一对应。
     */
    public record AdminExpenseRequest(String category, @NotBlank String title, BigDecimal amount,
                                      String occurredOn, String departmentId, String description) {
    }

    /**
     * 管理端报销记录，作为协同办公域内部传递的数据载体。
     */
    public record AdminExpenseClaim(String id, String claimNo, String period, int expenseCount,
                                    BigDecimal totalAmount, String status, String statusLabel,
                                    String expenseReportId, String submittedAt,
                                    String reimbursedAt, String remark, String createdAt,
                                    String updatedAt, List<AdminExpense> expenses) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record ClaimCreateRequest(String period, String remark) {
    }

    /**
     * 协同办公请求体，字段与契约 schema 一一对应。
     */
    public record ClaimSubmitRequest(String expenseReportId) {
    }

    // ---------------------------------------------------------------- 行政服务台

    /**
     * 目录记录，作为协同办公域内部传递的数据载体。
     */
    public record ServiceCatalog(String id, String code, String name, String category,
                                 String categoryLabel, int slaHours, String description,
                                 String status, String updatedAt) {
    }

    /**
     * 目录请求体，字段与契约 schema 一一对应。
     */
    public record ServiceCatalogRequest(@NotBlank String code, @NotBlank String name, String category,
                                        Integer slaHours, String description, String status) {
    }

    /**
     * 工单记录，作为协同办公域内部传递的数据载体。
     */
    public record Ticket(String id, String ticketNo, String catalogId, String catalogName,
                         String title, String description, String priority,
                         String priorityLabel, String requesterId, String requesterName,
                         String departmentId, String location, String assigneeId,
                         String assigneeName, String status, String statusLabel,
                         String submittedAt, String acceptedAt, String completedAt,
                         String closedAt, String solution, Integer rating, String remark,
                         String createdAt, String updatedAt) {
    }

    /**
     * 工单请求体，字段与契约 schema 一一对应。
     */
    public record TicketCreateRequest(@NotBlank String catalogId, @NotBlank String title, String description,
                                      String priority, String departmentId, String location,
                                      String remark) {
    }

    /**
     * 工单请求体，字段与契约 schema 一一对应。
     */
    public record TicketAcceptRequest(String assigneeId, String assigneeName, String remark) {
    }

    /**
     * 工单请求体，字段与契约 schema 一一对应。
     */
    public record TicketProcessRequest(String remark) {
    }

    /**
     * 工单请求体，字段与契约 schema 一一对应。
     */
    public record TicketCompleteRequest(String solution, Integer rating, String remark) {
    }

    /**
     * 工单记录，作为协同办公域内部传递的数据载体。
     */
    public record TicketLog(String id, String ticketId, String action, String actionLabel,
                            String operatorId, String operatorName, String detail,
                            String occurredAt) {
    }

    /**
     * 工单明细记录，作为协同办公域内部传递的数据载体。
     */
    public record TicketDetail(Ticket ticket, List<TicketLog> logs) {
    }
}
