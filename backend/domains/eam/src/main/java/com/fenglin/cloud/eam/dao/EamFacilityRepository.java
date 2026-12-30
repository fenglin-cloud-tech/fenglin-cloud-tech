package com.fenglin.cloud.eam.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.jdbc.core.RowMapper;

/**
 * 设施与空间行模型与结果集映射：字段与 V4__facility.sql 一一对应。
 * 业务读写 SQL 位于各设施服务类，此处只保留跨服务复用的行记录与映射器。
 */
public final class EamFacilityRepository {

    private EamFacilityRepository() {
    }

    /**
     * BuildingRow 行模型。
     */
    public record BuildingRow(String id, String code, String name, String address, String manager,
                       BigDecimal areaSqm, String status, String remark, int floorCount,
                       int roomCount, int seatTotal, int seatOccupied, Timestamp createdAt,
                       Timestamp updatedAt) {
    }

    /**
     * FloorRow 行模型。
     */
    public record FloorRow(String id, String buildingId, String buildingName, String code, String name,
                    int floorNo, BigDecimal areaSqm, String status, String remark, int roomCount,
                    int seatTotal, int seatOccupied, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * RoomRow 行模型。
     */
    public record RoomRow(String id, String buildingId, String buildingName, String floorId,
                   String floorName, String code, String name, String roomType,
                   BigDecimal areaSqm, int capacity, String status, String remark,
                   Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * WorkstationRow 行模型。
     */
    public record WorkstationRow(String id, String buildingId, String buildingName, String floorId,
                          String floorName, String roomId, String code, String zoneName,
                          String seatType, String status, String occupantId, String occupantName,
                          String departmentId, String departmentName, Timestamp assignedAt,
                          String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * MeetingRoomRow 行模型。
     */
    public record MeetingRoomRow(String id, String buildingId, String buildingName, String floorId,
                          String floorName, String roomId, String code, String name, int capacity,
                          String equipment, LocalTime openTime, LocalTime closeTime,
                          int minDurationMinutes, int maxDurationMinutes, int advanceDays,
                          boolean allowWeekend, String status, String remark, Timestamp createdAt,
                          Timestamp updatedAt) {
    }

    /**
     * BookingRow 行模型。
     */
    public record BookingRow(String id, String meetingRoomId, String roomCode, String roomName,
                      String buildingId, String floorId, String title, String organizerId,
                      String organizerName, String departmentName, LocalDate bookingDate,
                      LocalTime startTime, LocalTime endTime, int attendeeCount, String status,
                      String eventId, String cancelReason, String remark, Timestamp createdAt,
                      Timestamp updatedAt) {
    }

    /**
     * AccessRuleRow 行模型。
     */
    public record AccessRuleRow(String id, String subjectType, String subjectId, String subjectName,
                         String buildingId, String buildingName, String floorId, String floorName,
                         String zoneName, LocalDate validFrom, LocalDate validTo,
                         LocalTime timeStart, LocalTime timeEnd, String status, String remark,
                         Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * AccessRecordRow 行模型。
     */
    public record AccessRecordRow(String id, String subjectType, String subjectId, String subjectName,
                           String buildingId, String floorId, String deviceId, String deviceName,
                           String direction, String result, String reason, Timestamp occurredAt,
                           Timestamp createdAt) {
    }

    /**
     * VisitorRow 行模型。
     */
    public record VisitorRow(String id, String visitNo, String visitorName, String visitorPhone,
                      String visitorCompany, String hostId, String hostName, String hostDepartment,
                      String purpose, String buildingId, String buildingName, String floorId,
                      String floorName, String roomId, Timestamp scheduledStart,
                      Timestamp scheduledEnd, String status, String badgeNo,
                      Timestamp checkedInAt, Timestamp checkedOutAt, String eventId, String remark,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * EnergyMeterRow 行模型。
     */
    public record EnergyMeterRow(String id, String meterNo, String name, String meterType,
                          String buildingId, String buildingName, String floorId, String unit,
                          BigDecimal unitPrice, String status, String remark, Timestamp createdAt,
                          Timestamp updatedAt) {
    }

    /**
     * EnergyReadingRow 行模型。
     */
    public record EnergyReadingRow(String id, String meterId, String meterNo, String periodNo,
                            LocalDate readingDate, BigDecimal previousReading,
                            BigDecimal currentReading, BigDecimal usageAmount, String unit,
                            String reader, String remark, Timestamp createdAt) {
    }

    /**
     * EnergyAllocationRow 行模型。
     */
    public record EnergyAllocationRow(String id, String periodNo, String buildingId, String buildingName,
                               String floorId, String floorName, String meterType, String basis,
                               BigDecimal shareRatio, BigDecimal usageAmount,
                               BigDecimal allocatedAmount) {
    }

    /**
     * WorkOrderRow 行模型。
     */
    public record WorkOrderRow(String id, String orderNo, String orderType, String title,
                        String description, String buildingId, String buildingName, String floorId,
                        String roomId, String locationText, String priority, String status,
                        String reporterId, String reporterName, String assigneeId,
                        String assigneeName, String vendor, Timestamp submittedAt,
                        Timestamp acceptedAt, Timestamp startedAt, Timestamp completedAt,
                        Timestamp closedAt, BigDecimal cost, Integer rating, String resolution,
                        String cancelReason, String remark, Timestamp createdAt,
                        Timestamp updatedAt) {
    }

    public static final RowMapper<BuildingRow> BUILDING_MAPPER = (rs, i) -> new BuildingRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("address"), rs.getString("manager"), rs.getBigDecimal("area_sqm"),
            rs.getString("status"), rs.getString("remark"), rs.getInt("floor_count"),
            rs.getInt("room_count"), rs.getInt("seat_total"), rs.getInt("seat_occupied"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<FloorRow> FLOOR_MAPPER = (rs, i) -> new FloorRow(
            rs.getString("id"), rs.getString("building_id"), rs.getString("building_name"),
            rs.getString("code"), rs.getString("name"), rs.getInt("floor_no"),
            rs.getBigDecimal("area_sqm"), rs.getString("status"), rs.getString("remark"),
            rs.getInt("room_count"), rs.getInt("seat_total"), rs.getInt("seat_occupied"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<RoomRow> ROOM_MAPPER = (rs, i) -> new RoomRow(
            rs.getString("id"), rs.getString("building_id"), rs.getString("building_name"),
            rs.getString("floor_id"), rs.getString("floor_name"), rs.getString("code"),
            rs.getString("name"), rs.getString("room_type"), rs.getBigDecimal("area_sqm"),
            rs.getInt("capacity"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<WorkstationRow> WORKSTATION_MAPPER = (rs, i) -> new WorkstationRow(
            rs.getString("id"), rs.getString("building_id"), rs.getString("building_name"),
            rs.getString("floor_id"), rs.getString("floor_name"), rs.getString("room_id"),
            rs.getString("code"), rs.getString("zone_name"), rs.getString("seat_type"),
            rs.getString("status"), rs.getString("occupant_id"), rs.getString("occupant_name"),
            rs.getString("department_id"), rs.getString("department_name"),
            rs.getTimestamp("assigned_at"), rs.getString("remark"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<MeetingRoomRow> MEETING_ROOM_MAPPER = (rs, i) -> new MeetingRoomRow(
            rs.getString("id"), rs.getString("building_id"), rs.getString("building_name"),
            rs.getString("floor_id"), rs.getString("floor_name"), rs.getString("room_id"),
            rs.getString("code"), rs.getString("name"), rs.getInt("capacity"),
            rs.getString("equipment"), time(rs.getTime("open_time")),
            time(rs.getTime("close_time")), rs.getInt("min_duration_minutes"),
            rs.getInt("max_duration_minutes"), rs.getInt("advance_days"),
            rs.getBoolean("allow_weekend"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<BookingRow> BOOKING_MAPPER = (rs, i) -> new BookingRow(
            rs.getString("id"), rs.getString("meeting_room_id"), rs.getString("room_code"),
            rs.getString("room_name"), rs.getString("building_id"), rs.getString("floor_id"),
            rs.getString("title"), rs.getString("organizer_id"), rs.getString("organizer_name"),
            rs.getString("department_name"), localDate(rs.getDate("booking_date")),
            time(rs.getTime("start_time")), time(rs.getTime("end_time")),
            rs.getInt("attendee_count"), rs.getString("status"), rs.getString("event_id"),
            rs.getString("cancel_reason"), rs.getString("remark"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<AccessRuleRow> ACCESS_RULE_MAPPER = (rs, i) -> new AccessRuleRow(
            rs.getString("id"), rs.getString("subject_type"), rs.getString("subject_id"),
            rs.getString("subject_name"), rs.getString("building_id"),
            rs.getString("building_name"), rs.getString("floor_id"), rs.getString("floor_name"),
            rs.getString("zone_name"), localDate(rs.getDate("valid_from")),
            localDate(rs.getDate("valid_to")), time(rs.getTime("time_start")),
            time(rs.getTime("time_end")), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<AccessRecordRow> ACCESS_RECORD_MAPPER = (rs, i) -> new AccessRecordRow(
            rs.getString("id"), rs.getString("subject_type"), rs.getString("subject_id"),
            rs.getString("subject_name"), rs.getString("building_id"), rs.getString("floor_id"),
            rs.getString("device_id"), rs.getString("device_name"), rs.getString("pass_direction"),
            rs.getString("result"), rs.getString("reason"), rs.getTimestamp("occurred_at"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<VisitorRow> VISITOR_MAPPER = (rs, i) -> new VisitorRow(
            rs.getString("id"), rs.getString("visit_no"), rs.getString("visitor_name"),
            rs.getString("visitor_phone"), rs.getString("visitor_company"),
            rs.getString("host_id"), rs.getString("host_name"), rs.getString("host_department"),
            rs.getString("purpose"), rs.getString("building_id"), rs.getString("building_name"),
            rs.getString("floor_id"), rs.getString("floor_name"), rs.getString("room_id"),
            rs.getTimestamp("scheduled_start"), rs.getTimestamp("scheduled_end"),
            rs.getString("status"), rs.getString("badge_no"), rs.getTimestamp("checked_in_at"),
            rs.getTimestamp("checked_out_at"), rs.getString("event_id"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<EnergyMeterRow> ENERGY_METER_MAPPER = (rs, i) -> new EnergyMeterRow(
            rs.getString("id"), rs.getString("meter_no"), rs.getString("name"),
            rs.getString("meter_type"), rs.getString("building_id"),
            rs.getString("building_name"), rs.getString("floor_id"), rs.getString("unit"),
            rs.getBigDecimal("unit_price"), rs.getString("status"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<EnergyReadingRow> ENERGY_READING_MAPPER = (rs, i) ->
            new EnergyReadingRow(rs.getString("id"), rs.getString("meter_id"),
                    rs.getString("meter_no"), rs.getString("period_no"),
                    localDate(rs.getDate("reading_date")),
                    rs.getBigDecimal("previous_reading"), rs.getBigDecimal("current_reading"),
                    rs.getBigDecimal("usage_amount"), rs.getString("unit"), rs.getString("reader"),
                    rs.getString("remark"), rs.getTimestamp("created_at"));

    public static final RowMapper<EnergyAllocationRow> ENERGY_ALLOCATION_MAPPER = (rs, i) ->
            new EnergyAllocationRow(rs.getString("id"), rs.getString("period_no"),
                    rs.getString("building_id"), rs.getString("building_name"),
                    rs.getString("floor_id"), rs.getString("floor_name"),
                    rs.getString("meter_type"), rs.getString("basis"),
                    rs.getBigDecimal("share_ratio"), rs.getBigDecimal("usage_amount"),
                    rs.getBigDecimal("allocated_amount"));

    public static final RowMapper<WorkOrderRow> WORK_ORDER_MAPPER = (rs, i) -> new WorkOrderRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("order_type"),
            rs.getString("title"), rs.getString("description"), rs.getString("building_id"),
            rs.getString("building_name"), rs.getString("floor_id"), rs.getString("room_id"),
            rs.getString("location_text"), rs.getString("priority"), rs.getString("status"),
            rs.getString("reporter_id"), rs.getString("reporter_name"),
            rs.getString("assignee_id"), rs.getString("assignee_name"), rs.getString("vendor"),
            rs.getTimestamp("submitted_at"), rs.getTimestamp("accepted_at"),
            rs.getTimestamp("started_at"), rs.getTimestamp("completed_at"),
            rs.getTimestamp("closed_at"), rs.getBigDecimal("cost"),
            rs.getObject("rating") == null ? null : rs.getInt("rating"),
            rs.getString("resolution"), rs.getString("cancel_reason"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }

    private static LocalTime time(Time time) {
        return time == null ? null : time.toLocalTime();
    }
}
