package com.fenglin.cloud.oac.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

import com.fenglin.cloud.oac.service.OacSupport;

/**
 * 行政服务持久化行模型与结果集映射：字段与 V6__admin_service.sql 一一对应。
 */
public final class OacAdminRepository {

    private OacAdminRepository() {
    }

    /**
     * VehicleRow 行模型。
     */
    public record VehicleRow(String id, String plateNo, String model, int seats, String status,
                             String remark, String updatedAt) {
    }

    /**
     * DriverRow 行模型。
     */
    public record DriverRow(String id, String name, String phone, String licenseNo, String licenseType,
                            String status, String updatedAt) {
    }

    /**
     * TripRow 行模型。
     */
    public record TripRow(String id, String requestNo, String applicantId, String applicantName,
                          String departmentId, String purpose, String origin, String destination,
                          int passengerCount, String startTime, String endTime, String status,
                          String approverId, String approverName, String approvedAt, String rejectReason,
                          String vehicleId, String vehiclePlate, String driverId, String driverName,
                          BigDecimal startMileage, BigDecimal endMileage, BigDecimal distance,
                          String dispatchedAt, String returnedAt, String createdAt, String updatedAt) {
    }

    /**
     * VisitorRow 行模型。
     */
    public record VisitorRow(String id, String visitNo, String visitorName, String company, String phone,
                             String hostId, String hostName, String purpose, String visitStart,
                             String visitEnd, String status, String eamVisitId, String approverId,
                             String approverName, String approvedAt, String rejectReason,
                             String checkedInAt, String checkedOutAt, String remark, String createdAt,
                             String updatedAt) {
    }

    /**
     * PassRow 行模型。
     */
    public record PassRow(String id, String visitorId, String visitorName, String passNo, String gateId,
                          String area, String validFrom, String validTo, String status,
                          String eamAccessId, String issuedBy, String issuedByName, String issuedAt,
                          String revokedBy, String revokedAt, String remark) {
    }

    /**
     * SupplyItemRow 行模型。
     */
    public record SupplyItemRow(String id, String code, String name, String category, String unit,
                                BigDecimal unitPrice, String scmMaterialCode, int safetyStock,
                                String status, String updatedAt) {
    }

    /**
     * SupplyRequestRow 行模型。
     */
    public record SupplyRequestRow(String id, String requestNo, String requesterId, String requesterName,
                                   String departmentId, String purpose, String status, int totalQuantity,
                                   BigDecimal totalAmount, String approverId, String approverName,
                                   String approvedAt, String rejectReason, String issuedAt,
                                   String warehouseId, String createdAt, String updatedAt) {
    }

    /**
     * SupplyLineRow 行模型。
     */
    public record SupplyLineRow(String id, String requestId, String itemId, String itemCode,
                                String itemName, String unit, int quantity, int issuedQuantity,
                                BigDecimal unitPrice, BigDecimal amount, String warehouseId,
                                String scmStockRef) {
    }

    /**
     * SupplyIssueRow 行模型。
     */
    public record SupplyIssueRow(String id, String issueNo, String requestId, String requestNo,
                                 String warehouseId, int totalQuantity, BigDecimal amount, String status,
                                 String issuedBy, String issuedByName, String issuedAt, String remark) {
    }

    /**
     * MealMenuRow 行模型。
     */
    public record MealMenuRow(String id, String menuDate, String mealType, String items,
                              BigDecimal price, String cutoffTime, String status, String updatedAt) {
    }

    /**
     * MealOrderRow 行模型。
     */
    public record MealOrderRow(String id, String orderNo, String menuId, String menuDate, String mealType,
                               String userId, String userName, String departmentId, int quantity,
                               BigDecimal unitPrice, BigDecimal amount, BigDecimal subsidyAmount,
                               String status, String remark, String createdAt, String updatedAt) {
    }

    /**
     * SubsidyRow 行模型。
     */
    public record SubsidyRow(String id, String period, String userId, String userName,
                             String departmentId, int orderCount, int mealCount, BigDecimal amount,
                             String status, String generatedAt, String issuedAt) {
    }

    /**
     * DormRoomRow 行模型。
     */
    public record DormRoomRow(String id, String building, String roomNo, int capacity, int occupied,
                              String gender, String status, String remark, String updatedAt) {
    }

    /**
     * DormAssignmentRow 行模型。
     */
    public record DormAssignmentRow(String id, String roomId, String building, String roomNo,
                                    String bedNo, String employeeId, String employeeName,
                                    String departmentId, String checkInDate, String checkOutDate,
                                    String status, String remark, String createdAt, String updatedAt) {
    }

    /**
     * ExpenseRow 行模型。
     */
    public record ExpenseRow(String id, String expenseNo, String category, String title,
                             BigDecimal amount, String occurredOn, String departmentId,
                             String applicantId, String applicantName, String status, String description,
                             String approverId, String approverName, String approvedAt,
                             String rejectReason, String claimId, String submittedAt, String createdAt,
                             String updatedAt) {
    }

    /**
     * ClaimRow 行模型。
     */
    public record ClaimRow(String id, String claimNo, String period, int expenseCount,
                           BigDecimal totalAmount, String status, String expenseReportId,
                           String submittedAt, String reimbursedAt, String remark, String createdAt,
                           String updatedAt) {
    }

    /**
     * CatalogRow 行模型。
     */
    public record CatalogRow(String id, String code, String name, String category, int slaHours,
                             String description, String status, String updatedAt) {
    }

    /**
     * TicketRow 行模型。
     */
    public record TicketRow(String id, String ticketNo, String catalogId, String catalogName,
                            String title, String description, String priority, String requesterId,
                            String requesterName, String departmentId, String location,
                            String assigneeId, String assigneeName, String status, String submittedAt,
                            String acceptedAt, String completedAt, String closedAt, String solution,
                            Integer rating, String remark, String createdAt, String updatedAt) {
    }

    /**
     * TicketLogRow 行模型。
     */
    public record TicketLogRow(String id, String ticketId, String action, String operatorId,
                               String operatorName, String detail, String occurredAt) {
    }

    public static final RowMapper<VehicleRow> VEHICLE_MAPPER = (rs, index) -> new VehicleRow(
            rs.getString("id"), rs.getString("plate_no"), rs.getString("model"),
            rs.getInt("seats"), rs.getString("status"), rs.getString("remark"),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<DriverRow> DRIVER_MAPPER = (rs, index) -> new DriverRow(
            rs.getString("id"), rs.getString("name"), rs.getString("phone"),
            rs.getString("license_no"), rs.getString("license_type"), rs.getString("status"),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<TripRow> TRIP_MAPPER = (rs, index) -> new TripRow(
            rs.getString("id"), rs.getString("request_no"), rs.getString("applicant_id"),
            rs.getString("applicant_name"), rs.getString("department_id"),
            rs.getString("purpose"), rs.getString("origin"), rs.getString("destination"),
            rs.getInt("passenger_count"), OacSupport.iso(rs.getTimestamp("start_time")),
            OacSupport.iso(rs.getTimestamp("end_time")), rs.getString("status"),
            rs.getString("approver_id"), rs.getString("approver_name"),
            OacSupport.iso(rs.getTimestamp("approved_at")), rs.getString("reject_reason"),
            rs.getString("vehicle_id"), rs.getString("vehicle_plate"), rs.getString("driver_id"),
            rs.getString("driver_name"), rs.getBigDecimal("start_mileage"),
            rs.getBigDecimal("end_mileage"), rs.getBigDecimal("distance"),
            OacSupport.iso(rs.getTimestamp("dispatched_at")),
            OacSupport.iso(rs.getTimestamp("returned_at")),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<VisitorRow> VISITOR_MAPPER = (rs, index) -> new VisitorRow(
            rs.getString("id"), rs.getString("visit_no"), rs.getString("visitor_name"),
            rs.getString("company"), rs.getString("phone"), rs.getString("host_id"),
            rs.getString("host_name"), rs.getString("purpose"),
            OacSupport.iso(rs.getTimestamp("visit_start")),
            OacSupport.iso(rs.getTimestamp("visit_end")), rs.getString("status"),
            rs.getString("eam_visit_id"), rs.getString("approver_id"),
            rs.getString("approver_name"), OacSupport.iso(rs.getTimestamp("approved_at")),
            rs.getString("reject_reason"), OacSupport.iso(rs.getTimestamp("checked_in_at")),
            OacSupport.iso(rs.getTimestamp("checked_out_at")), rs.getString("remark"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<PassRow> PASS_MAPPER = (rs, index) -> new PassRow(
            rs.getString("id"), rs.getString("visitor_id"), rs.getString("visitor_name"),
            rs.getString("pass_no"), rs.getString("gate_id"), rs.getString("area"),
            OacSupport.iso(rs.getTimestamp("valid_from")),
            OacSupport.iso(rs.getTimestamp("valid_to")), rs.getString("status"),
            rs.getString("eam_access_id"), rs.getString("issued_by"),
            rs.getString("issued_by_name"), OacSupport.iso(rs.getTimestamp("issued_at")),
            rs.getString("revoked_by"), OacSupport.iso(rs.getTimestamp("revoked_at")),
            rs.getString("remark"));

    public static final RowMapper<SupplyItemRow> SUPPLY_ITEM_MAPPER = (rs, index) -> new SupplyItemRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("category"), rs.getString("unit"), rs.getBigDecimal("unit_price"),
            rs.getString("scm_material_code"), rs.getInt("safety_stock"),
            rs.getString("status"), OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<SupplyRequestRow> SUPPLY_REQUEST_MAPPER =
            (rs, index) -> new SupplyRequestRow(rs.getString("id"), rs.getString("request_no"),
                    rs.getString("requester_id"), rs.getString("requester_name"),
                    rs.getString("department_id"), rs.getString("purpose"),
                    rs.getString("status"), rs.getInt("total_quantity"),
                    rs.getBigDecimal("total_amount"), rs.getString("approver_id"),
                    rs.getString("approver_name"), OacSupport.iso(rs.getTimestamp("approved_at")),
                    rs.getString("reject_reason"), OacSupport.iso(rs.getTimestamp("issued_at")),
                    rs.getString("warehouse_id"), OacSupport.iso(rs.getTimestamp("created_at")),
                    OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<SupplyLineRow> SUPPLY_LINE_MAPPER = (rs, index) -> new SupplyLineRow(
            rs.getString("id"), rs.getString("request_id"), rs.getString("item_id"),
            rs.getString("item_code"), rs.getString("item_name"), rs.getString("unit"),
            rs.getInt("quantity"), rs.getInt("issued_quantity"),
            rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
            rs.getString("warehouse_id"), rs.getString("scm_stock_ref"));

    public static final RowMapper<SupplyIssueRow> SUPPLY_ISSUE_MAPPER = (rs, index) -> new SupplyIssueRow(
            rs.getString("id"), rs.getString("issue_no"), rs.getString("request_id"),
            rs.getString("request_no"), rs.getString("warehouse_id"),
            rs.getInt("total_quantity"), rs.getBigDecimal("amount"), rs.getString("status"),
            rs.getString("issued_by"), rs.getString("issued_by_name"),
            OacSupport.iso(rs.getTimestamp("issued_at")), rs.getString("remark"));

    public static final RowMapper<MealMenuRow> MEAL_MENU_MAPPER = (rs, index) -> new MealMenuRow(
            rs.getString("id"), OacSupport.text(rs.getDate("menu_date").toLocalDate()),
            rs.getString("meal_type"), rs.getString("items"), rs.getBigDecimal("price"),
            rs.getString("cutoff_time"), rs.getString("status"),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<MealOrderRow> MEAL_ORDER_MAPPER = (rs, index) -> new MealOrderRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("menu_id"),
            OacSupport.text(rs.getDate("menu_date").toLocalDate()), rs.getString("meal_type"),
            rs.getString("user_id"), rs.getString("user_name"), rs.getString("department_id"),
            rs.getInt("quantity"), rs.getBigDecimal("unit_price"), rs.getBigDecimal("amount"),
            rs.getBigDecimal("subsidy_amount"), rs.getString("status"), rs.getString("remark"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<SubsidyRow> SUBSIDY_MAPPER = (rs, index) -> new SubsidyRow(
            rs.getString("id"), rs.getString("period"), rs.getString("user_id"),
            rs.getString("user_name"), rs.getString("department_id"), rs.getInt("order_count"),
            rs.getInt("meal_count"), rs.getBigDecimal("amount"), rs.getString("status"),
            OacSupport.iso(rs.getTimestamp("generated_at")),
            OacSupport.iso(rs.getTimestamp("issued_at")));

    public static final RowMapper<DormRoomRow> DORM_ROOM_MAPPER = (rs, index) -> new DormRoomRow(
            rs.getString("id"), rs.getString("building"), rs.getString("room_no"),
            rs.getInt("capacity"), rs.getInt("occupied"), rs.getString("gender"),
            rs.getString("status"), rs.getString("remark"),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<DormAssignmentRow> DORM_ASSIGNMENT_MAPPER =
            (rs, index) -> new DormAssignmentRow(rs.getString("id"), rs.getString("room_id"),
                    rs.getString("building"), rs.getString("room_no"), rs.getString("bed_no"),
                    rs.getString("employee_id"), rs.getString("employee_name"),
                    rs.getString("department_id"), dateText(rs.getDate("check_in_date")),
                    dateText(rs.getDate("check_out_date")), rs.getString("status"),
                    rs.getString("remark"), OacSupport.iso(rs.getTimestamp("created_at")),
                    OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<ExpenseRow> EXPENSE_MAPPER = (rs, index) -> new ExpenseRow(
            rs.getString("id"), rs.getString("expense_no"), rs.getString("category"),
            rs.getString("title"), rs.getBigDecimal("amount"),
            dateText(rs.getDate("occurred_on")), rs.getString("department_id"),
            rs.getString("applicant_id"), rs.getString("applicant_name"), rs.getString("status"),
            rs.getString("description"), rs.getString("approver_id"), rs.getString("approver_name"),
            OacSupport.iso(rs.getTimestamp("approved_at")), rs.getString("reject_reason"),
            rs.getString("claim_id"), OacSupport.iso(rs.getTimestamp("submitted_at")),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<ClaimRow> CLAIM_MAPPER = (rs, index) -> new ClaimRow(
            rs.getString("id"), rs.getString("claim_no"), rs.getString("period"),
            rs.getInt("expense_count"), rs.getBigDecimal("total_amount"), rs.getString("status"),
            rs.getString("expense_report_id"), OacSupport.iso(rs.getTimestamp("submitted_at")),
            OacSupport.iso(rs.getTimestamp("reimbursed_at")), rs.getString("remark"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<CatalogRow> CATALOG_MAPPER = (rs, index) -> new CatalogRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("category"), rs.getInt("sla_hours"), rs.getString("description"),
            rs.getString("status"), OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<TicketRow> TICKET_MAPPER = (rs, index) -> new TicketRow(
            rs.getString("id"), rs.getString("ticket_no"), rs.getString("catalog_id"),
            rs.getString("catalog_name"), rs.getString("title"), rs.getString("description"),
            rs.getString("priority"), rs.getString("requester_id"), rs.getString("requester_name"),
            rs.getString("department_id"), rs.getString("location"), rs.getString("assignee_id"),
            rs.getString("assignee_name"), rs.getString("status"),
            OacSupport.iso(rs.getTimestamp("submitted_at")),
            OacSupport.iso(rs.getTimestamp("accepted_at")),
            OacSupport.iso(rs.getTimestamp("completed_at")),
            OacSupport.iso(rs.getTimestamp("closed_at")), rs.getString("solution"),
            rs.getObject("rating") == null ? null : rs.getInt("rating"), rs.getString("remark"),
            OacSupport.iso(rs.getTimestamp("created_at")),
            OacSupport.iso(rs.getTimestamp("updated_at")));

    public static final RowMapper<TicketLogRow> TICKET_LOG_MAPPER = (rs, index) -> new TicketLogRow(
            rs.getString("id"), rs.getString("ticket_id"), rs.getString("action"),
            rs.getString("operator_id"), rs.getString("operator_name"), rs.getString("detail"),
            OacSupport.iso(rs.getTimestamp("occurred_at")));

    private static String dateText(Date value) {
        return value == null ? null : OacSupport.text(value.toLocalDate());
    }

    static LocalDate localDate(String value, String field) {
        return OacSupport.dateOrNull(value, field);
    }
}
