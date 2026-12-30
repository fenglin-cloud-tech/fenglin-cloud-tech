package com.fenglin.cloud.eam;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 设施与空间接口出参/入参：与 ecosystem/contracts/openapi/eam.yaml 的 Facility 相关 schema
 * 一一对应。金额为 DECIMAL(20,2)，面积 DECIMAL(14,2)，日期 yyyy-MM-dd，时间为 HH:mm:ss，
 * 日期时间为 ISO-8601。
 */
public final class EamFacilityDtos {

    private EamFacilityDtos() {
    }

    // ---------------------------------------------------------------- 楼宇 / 楼层 / 房间

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Building(String id, String code, String name, String address, String manager,
                           BigDecimal areaSqm, String status, String remark, int floorCount,
                           int roomCount, int seatTotal, int seatOccupied,
                           BigDecimal occupancyRate, String createdAt, String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record BuildingRequest(@NotBlank String code, @NotBlank String name, String address, String manager,
                                  BigDecimal areaSqm, String status, String remark) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Floor(String id, String buildingId, String buildingName, String code, String name,
                        int floorNo, BigDecimal areaSqm, String status, String remark, int roomCount,
                        int seatTotal, int seatOccupied, BigDecimal occupancyRate, String createdAt,
                        String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record FloorRequest(@NotBlank String buildingId, @NotBlank String code, @NotBlank String name,
                               Integer floorNo, BigDecimal areaSqm, String status, String remark) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Room(String id, String buildingId, String buildingName, String floorId,
                       String floorName, String code, String name, String roomType,
                       String roomTypeLabel, BigDecimal areaSqm, int capacity, String status,
                       String remark, String createdAt, String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record RoomRequest(@NotBlank String buildingId, @NotBlank String floorId, @NotBlank String code,
                              @NotBlank String name, String roomType, BigDecimal areaSqm, Integer capacity,
                              String status, String remark) {
    }

    /**
     * 明细记录，作为资产设备域内部传递的数据载体。
     */
    public record BuildingDetail(Building building, List<Floor> floors, List<Room> rooms) {
    }

    // ---------------------------------------------------------------- 工位与占用率

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Workstation(String id, String buildingId, String buildingName, String floorId,
                              String floorName, String roomId, String code, String zoneName,
                              String seatType, String seatTypeLabel, String status,
                              String statusLabel, String occupantId, String occupantName,
                              String departmentId, String departmentName, String assignedAt,
                              String remark, String createdAt, String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record WorkstationRequest(String buildingId, @NotBlank String floorId, String roomId, @NotBlank String code,
                                     String zoneName, String seatType, String status,
                                     String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record AssignRequest(@NotBlank String occupantId, @NotBlank String occupantName, String departmentId,
                                String departmentName) {
    }

    /**
     * 项目记录，作为资产设备域内部传递的数据载体。
     */
    public record OccupancyItem(String buildingId, String buildingName, String floorId,
                                String floorName, int totalSeats, int occupiedSeats,
                                int vacantSeats, int maintenanceSeats, BigDecimal occupancyRate) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Occupancy(int totalSeats, int occupiedSeats, int vacantSeats, int reservedSeats,
                            int maintenanceSeats, BigDecimal occupancyRate,
                            List<OccupancyItem> byBuilding, List<OccupancyItem> byFloor) {
    }

    // ---------------------------------------------------------------- 会议室与会预约

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record MeetingRoom(String id, String buildingId, String buildingName, String floorId,
                              String floorName, String roomId, String code, String name,
                              int capacity, String equipment, String openTime, String closeTime,
                              int minDurationMinutes, int maxDurationMinutes, int advanceDays,
                              boolean allowWeekend, String status, String remark, String createdAt,
                              String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record MeetingRoomRequest(@NotBlank String buildingId, @NotBlank String floorId, String roomId,
                                     @NotBlank String code, @NotBlank String name, Integer capacity,
                                     String equipment, String openTime, String closeTime, Integer minDurationMinutes,
                                     Integer maxDurationMinutes, Integer advanceDays, Boolean allowWeekend,
                                     String status, String remark) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Booking(String id, String meetingRoomId, String roomCode, String roomName,
                          String buildingId, String floorId, String title, String organizerId,
                          String organizerName, String departmentName, String bookingDate,
                          String startTime, String endTime, int attendeeCount, String status,
                          String statusLabel, String eventId, String cancelReason, String remark,
                          String createdAt, String updatedAt) {
    }

    /**
     * 分页记录，作为资产设备域内部传递的数据载体。
     */
    public record BookingPage(List<Booking> items, int total, int page, int size) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record BookingRequest(@NotBlank String meetingRoomId, @NotBlank String title, String organizerId,
                                 String organizerName, String departmentName, String bookingDate,
                                 String startTime, String endTime, Integer attendeeCount,
                                 String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record CancelRequest(@NotBlank String reason) {
    }

    // ---------------------------------------------------------------- 门禁权限与通行记录

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record AccessRule(String id, String subjectType, String subjectId, String subjectName,
                             String buildingId, String buildingName, String floorId,
                             String floorName, String zoneName, String validFrom, String validTo,
                             String timeStart, String timeEnd, String status, String remark,
                             String createdAt, String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record AccessRuleRequest(String subjectType, @NotBlank String subjectId, String subjectName,
                                    String buildingId, String floorId, String zoneName,
                                    String validFrom, String validTo, String timeStart,
                                    String timeEnd, String status, String remark) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record AccessRecord(String id, String subjectType, String subjectId, String subjectName,
                               String buildingId, String floorId, String deviceId, String deviceName,
                               String direction, String directionLabel, String result,
                               String resultLabel, String reason, String occurredAt,
                               String createdAt) {
    }

    /**
     * 分页记录，作为资产设备域内部传递的数据载体。
     */
    public record AccessRecordPage(List<AccessRecord> items, int total, int page, int size) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record AccessRequest(String subjectType, @NotBlank String subjectId, String subjectName,
                                String buildingId, String floorId, @NotBlank String deviceId,
                                String direction) {
    }

    // ---------------------------------------------------------------- 访客

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Visitor(String id, String visitNo, String visitorName, String visitorPhone,
                          String visitorCompany, String hostId, String hostName,
                          String hostDepartment, String purpose, String buildingId,
                          String buildingName, String floorId, String floorName, String roomId,
                          String scheduledStart, String scheduledEnd, String status,
                          String statusLabel, String badgeNo, String checkedInAt,
                          String checkedOutAt, String eventId, String remark, String createdAt,
                          String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record VisitorRequest(@NotBlank String visitorName, String visitorPhone, String visitorCompany,
                                 @NotBlank String hostId, String hostName, String hostDepartment,
                                 String purpose, String buildingId, String floorId, String roomId,
                                 String scheduledStart, String scheduledEnd, String remark) {
    }

    /**
     * 分页记录，作为资产设备域内部传递的数据载体。
     */
    public record VisitorPage(List<Visitor> items, int total, int page, int size) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record CheckInRequest(String deviceId) {
    }

    // ---------------------------------------------------------------- 能耗

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record EnergyMeter(String id, String meterNo, String name, String meterType,
                              String meterTypeLabel, String buildingId, String buildingName,
                              String floorId, String unit, BigDecimal unitPrice, String status,
                              String remark, String createdAt, String updatedAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record EnergyMeterRequest(@NotBlank String meterNo, @NotBlank String name, String meterType,
                                     @NotBlank String buildingId, String floorId, @NotBlank String unit,
                                     BigDecimal unitPrice, String status, String remark) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record EnergyReading(String id, String meterId, String meterNo, String period,
                                String readingDate, BigDecimal previousReading,
                                BigDecimal currentReading, BigDecimal usageAmount, String unit,
                                String reader, String remark, String createdAt) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record EnergyReadingRequest(@NotBlank String meterId, String period, String readingDate,
                                       BigDecimal currentReading, String reader, String remark) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record EnergyAllocation(String id, String period, String buildingId,
                                   String buildingName, String floorId, String floorName,
                                   String meterType, String meterTypeLabel, String basis,
                                   String basisLabel, BigDecimal shareRatio, BigDecimal usageAmount,
                                   BigDecimal allocatedAmount) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record EnergyAllocationRequest(String period, String basis) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record EnergyAllocationResult(String period, String basis, String basisLabel,
                                         BigDecimal totalAmount,
                                         List<EnergyAllocation> items) {
    }

    // ---------------------------------------------------------------- 物业工单

    /**
     * 订单记录，作为资产设备域内部传递的数据载体。
     */
    public record WorkOrder(String id, String orderNo, String orderType, String orderTypeLabel,
                            String title, String description, String buildingId,
                            String buildingName, String floorId, String roomId,
                            String locationText, String priority, String priorityLabel,
                            String status, String statusLabel, String reporterId,
                            String reporterName, String assigneeId, String assigneeName,
                            String vendor, String submittedAt, String acceptedAt, String startedAt,
                            String completedAt, String closedAt, BigDecimal cost, Integer rating,
                            String resolution, String cancelReason, String remark, String createdAt,
                            String updatedAt) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record WorkOrderRequest(String orderType, @NotBlank String title, @NotBlank String description,
                                   String buildingId, String floorId, String roomId,
                                   String locationText, String priority, String reporterId,
                                   String reporterName, String vendor, String remark) {
    }

    /**
     * 订单分页记录，作为资产设备域内部传递的数据载体。
     */
    public record WorkOrderPage(List<WorkOrder> items, int total, int page, int size) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record AcceptRequest(String assigneeId, String assigneeName, String vendor) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record CompleteRequest(String resolution, BigDecimal cost) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record CloseRequest(Integer rating, String remark) {
    }

    // ---------------------------------------------------------------- 总览与元数据

    /**
     * 设施记录，作为资产设备域内部传递的数据载体。
     */
    public record FacilityTotals(int buildings, int floors, int rooms, int meetingRooms,
                                 int totalSeats, int occupiedSeats, BigDecimal occupancyRate,
                                 int bookingsToday, int visitorsToday, int pendingVisitors,
                                 int openWorkOrders, BigDecimal energyAmount) {
    }

    /**
     * 设施记录，作为资产设备域内部传递的数据载体。
     */
    public record FacilityOverview(String period, FacilityTotals totals,
                                   List<OccupancyItem> byBuilding, List<Booking> todayBookings,
                                   List<Visitor> activeVisitors,
                                   List<EnergyAllocation> energyAllocations,
                                   List<WorkOrder> openWorkOrders) {
    }

    /**
     * 设施元数据记录，作为资产设备域内部传递的数据载体。
     */
    public record FacilityMeta(List<Option> roomTypes, List<Option> seatTypes,
                               List<Option> seatStatuses, List<Option> bookingStatuses,
                               List<Option> visitorStatuses, List<Option> accessResults,
                               List<Option> energyTypes, List<Option> allocationBases,
                               List<Option> workOrderTypes, List<Option> workOrderStatuses,
                               List<Option> priorities) {
    }

    /**
     * 选项记录，作为资产设备域内部传递的数据载体。
     */
    public record Option(String code, String name) {
    }
}
