package com.fenglin.cloud.eam.service;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.dao.EamFacilityRepository;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.BookingRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.MeetingRoomRow;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Booking;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BookingPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BookingRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CancelRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.MeetingRoom;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.MeetingRoomRequest;
import com.fenglin.cloud.eam.event.EamTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 会议室与预约：会议室台账、预约规则（开放时段/时长/提前天数/周末）与冲突校验。
 *
 * <p>同一会议室同一日期的时间区间重叠视为冲突（首尾相接不算冲突），已取消的预约不占用时段；
 * 预约成功后在同一事务内写入 Outbox 并发布 {@code fl.eam.facility.booked.v1}。</p>
 */
@Service
public class EamBookingService {

    private static final Set<String> BOOKING_STATUSES = Set.of("BOOKED", "CANCELLED", "FINISHED");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public EamBookingService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                             AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 会议室

    /**
     * 处理相关数据，入参依次为检索关键字、buildingId 入参、状态。
     *
     * @param keyword 检索关键字
     *
     * @param buildingId buildingId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<MeetingRoom> meetingRooms(String keyword, String buildingId, String status) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.building_id, b.name AS building_name, m.floor_id,
                       f.name AS floor_name, m.room_id, m.code, m.name, m.capacity, m.equipment,
                       m.open_time, m.close_time, m.min_duration_minutes, m.max_duration_minutes,
                       m.advance_days, m.allow_weekend, m.status, m.remark, m.created_at,
                       m.updated_at
                FROM eam_meeting_room m
                JOIN eam_building b ON b.id = m.building_id AND b.tenant_id = m.tenant_id
                JOIN eam_floor f ON f.id = m.floor_id AND f.tenant_id = m.tenant_id
                WHERE m.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(m.code) LIKE ? OR LOWER(m.name) LIKE ?"
                    + " OR LOWER(m.equipment) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (buildingId != null && !buildingId.isBlank()) {
            sql.append(" AND m.building_id = ?");
            args.add(buildingId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND m.status = ?");
            args.add(EamSupport.enumValue(status, STATUSES, "状态", null));
        }
        sql.append(" ORDER BY m.code");
        return jdbc.query(sql.toString(), EamFacilityRepository.MEETING_ROOM_MAPPER, args.toArray())
                .stream().map(this::toMeetingRoom).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MeetingRoom createMeetingRoom(MeetingRoomRequest request) {
        String tenantId = EamSupport.requireTenant();
        String buildingId = EamSupport.requireText(request.buildingId(), "所属楼宇");
        String floorId = EamSupport.requireText(request.floorId(), "所属楼层");
        requireBuildingFloor(tenantId, buildingId, floorId);
        String code = EamSupport.requireText(request.code(), "会议室编码");
        String name = EamSupport.requireText(request.name(), "会议室名称");
        int capacity = EamSupport.intValue(request.capacity(), 8, "容纳人数", 1, 500);
        LocalTime open = request.openTime() == null || request.openTime().isBlank()
                ? LocalTime.of(8, 30) : EamFacilitySupport.time(request.openTime(), "开放开始时间");
        LocalTime close = request.closeTime() == null || request.closeTime().isBlank()
                ? LocalTime.of(18, 0) : EamFacilitySupport.time(request.closeTime(), "开放结束时间");
        if (!open.isBefore(close)) {
            throw ApiException.badRequest("开放开始时间必须早于结束时间");
        }
        int minDuration = EamSupport.intValue(request.minDurationMinutes(), 30, "最短预约时长", 5,
                1440);
        int maxDuration = EamSupport.intValue(request.maxDurationMinutes(), 240, "最长预约时长",
                minDuration, 1440);
        int advanceDays = EamSupport.intValue(request.advanceDays(), 14, "可提前预约天数", 1, 365);
        String id = EamSupport.id("mr");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_meeting_room (id, tenant_id, building_id, floor_id, room_id,
                        code, name, capacity, equipment, open_time, close_time,
                        min_duration_minutes, max_duration_minutes, advance_days, allow_weekend,
                        status, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, buildingId, floorId,
                    EamSupport.trimToNull(request.roomId()), code, name, capacity,
                    EamFacilitySupport.optionalText(request.equipment(), 200, "设备说明"), open,
                    close, minDuration, maxDuration, advanceDays,
                    request.allowWeekend() != null && request.allowWeekend(),
                    EamSupport.enumValue(request.status(), STATUSES, "状态", "ACTIVE"),
                    EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("会议室编码已存在：" + code);
        }
        audit(tenantId, "EAM_FACILITY_MEETING_ROOM_CREATE", id, "新增会议室 " + code + " " + name);
        return requireMeetingRoomView(tenantId, id);
    }

    // ---------------------------------------------------------------- 预约

    /**
     * 处理相关数据，入参依次为roomId 入参、业务日期、状态、页码、每页条数。
     *
     * @param roomId roomId 入参
     *
     * @param date 业务日期
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public BookingPage bookings(String roomId, String date, String status, String page, String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (roomId != null && !roomId.isBlank()) {
            where.append(" AND meeting_room_id = ?");
            args.add(roomId.trim());
        }
        if (date != null && !date.isBlank()) {
            where.append(" AND booking_date = ?");
            args.add(EamFacilitySupport.dateOrNull(date, "预约日期"));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EamSupport.enumValue(status, BOOKING_STATUSES, "预约状态", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_room_booking" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Booking> items = jdbc.query("""
                        SELECT id, meeting_room_id, room_code, room_name, building_id, floor_id,
                               title, organizer_id, organizer_name, department_name, booking_date,
                               start_time, end_time, attendee_count, status, event_id,
                               cancel_reason, remark, created_at, updated_at
                        FROM eam_room_booking
                        """ + where + " ORDER BY booking_date DESC, start_time DESC LIMIT ? OFFSET ?",
                EamFacilityRepository.BOOKING_MAPPER, pageArgs.toArray()).stream()
                .map(this::toBooking).toList();
        return new BookingPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理明细，入参依次为bookingId 入参。
     *
     * @param bookingId bookingId 入参
     *
     * @return 明细
     */
    public Booking bookingDetail(String bookingId) {
        String tenantId = EamSupport.requireTenant();
        BookingRow row = requireBooking(tenantId, bookingId);
        return toBooking(row);
    }

    /** 指定日期仍有效的预约，供设施总览使用。 */
    public List<Booking> bookingsOn(LocalDate date, int limit) {
        String tenantId = EamSupport.requireTenant();
        return jdbc.query("""
                        SELECT id, meeting_room_id, room_code, room_name, building_id, floor_id,
                               title, organizer_id, organizer_name, department_name, booking_date,
                               start_time, end_time, attendee_count, status, event_id,
                               cancel_reason, remark, created_at, updated_at
                        FROM eam_room_booking
                        WHERE tenant_id = ? AND booking_date = ? AND status = 'BOOKED'
                        ORDER BY start_time LIMIT ?
                        """, EamFacilityRepository.BOOKING_MAPPER, tenantId, date, limit).stream()
                .map(this::toBooking).toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Booking book(BookingRequest request) {
        String tenantId = EamSupport.requireTenant();
        String meetingRoomId = EamSupport.requireText(request.meetingRoomId(), "会议室");
        MeetingRoomRow room = requireMeetingRoom(tenantId, meetingRoomId);
        if (!"ACTIVE".equals(room.status())) {
            throw EamSupport.conflict("会议室 " + room.code() + " 已停用，不可预约");
        }
        String title = EamSupport.requireText(request.title(), "会议主题");
        LocalDate bookingDate = EamFacilitySupport.dateOrNull(request.bookingDate(), "预约日期");
        if (bookingDate == null) {
            throw ApiException.badRequest("预约日期不能为空");
        }
        LocalDate today = LocalDate.now();
        if (bookingDate.isBefore(today)) {
            throw ApiException.badRequest("预约日期不能早于今天：" + bookingDate);
        }
        if (bookingDate.isAfter(today.plusDays(room.advanceDays()))) {
            throw ApiException.badRequest("会议室 " + room.code() + " 最多可提前 "
                    + room.advanceDays() + " 天预约");
        }
        DayOfWeek weekDay = bookingDate.getDayOfWeek();
        boolean weekend = weekDay == DayOfWeek.SATURDAY || weekDay == DayOfWeek.SUNDAY;
        if (weekend && !room.allowWeekend()) {
            throw ApiException.badRequest("会议室 " + room.code() + " 周末不开放预约");
        }
        LocalTime start = EamFacilitySupport.time(request.startTime(), "开始时间");
        LocalTime end = EamFacilitySupport.time(request.endTime(), "结束时间");
        if (!start.isBefore(end)) {
            throw ApiException.badRequest("开始时间必须早于结束时间");
        }
        if (start.isBefore(room.openTime()) || end.isAfter(room.closeTime())) {
            throw ApiException.badRequest("预约时段须在开放时间 " + room.openTime() + "-"
                    + room.closeTime() + " 内");
        }
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes < room.minDurationMinutes() || minutes > room.maxDurationMinutes()) {
            throw ApiException.badRequest("预约时长须在 " + room.minDurationMinutes() + "-"
                    + room.maxDurationMinutes() + " 分钟之间");
        }
        int attendeeCount = EamSupport.intValue(request.attendeeCount(), 1, "参会人数", 1,
                Math.max(room.capacity(), 1));
        requireNoConflict(tenantId, meetingRoomId, bookingDate, start, end);
        String id = EamSupport.id("bkg");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO eam_room_booking (id, tenant_id, meeting_room_id, room_code, room_name,
                    building_id, floor_id, title, organizer_id, organizer_name, department_name,
                    booking_date, start_time, end_time, attendee_count, status, event_id,
                    cancel_reason, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'BOOKED', NULL, NULL, ?, ?,
                    ?)
                """, id, tenantId, meetingRoomId, room.code(), room.name(), room.buildingId(),
                room.floorId(), title, EamSupport.trimToNull(request.organizerId()),
                EamSupport.trimToNull(request.organizerName()),
                EamFacilitySupport.optionalText(request.departmentName(), 64, "预订部门"),
                bookingDate, start, end, attendeeCount,
                EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        String eventId = publish(tenantId, id, room, title, request, bookingDate, start, end,
                attendeeCount, now);
        jdbc.update("UPDATE eam_room_booking SET event_id = ? WHERE tenant_id = ? AND id = ?",
                eventId, tenantId, id);
        audit(tenantId, "EAM_FACILITY_BOOKING_CREATE", id, "预约会议室 " + room.code() + " "
                + bookingDate + " " + start + "-" + end + "，事件=" + eventId);
        return bookingDetail(id);
    }

    /**
     * 取消相关数据，入参依次为bookingId 入参、请求体。
     *
     * @param bookingId bookingId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Booking cancel(String bookingId, CancelRequest request) {
        String tenantId = EamSupport.requireTenant();
        BookingRow row = requireBooking(tenantId, bookingId);
        if (!"BOOKED".equals(row.status())) {
            throw EamSupport.conflict("只有已预约的会议可以取消，当前状态："
                    + EamFacilitySupport.bookingStatusLabel(row.status()));
        }
        String reason = request == null ? null
                : EamFacilitySupport.optionalText(request.reason(), 200, "取消原因");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_room_booking SET status = 'CANCELLED', cancel_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, reason, now, tenantId, bookingId);
        audit(tenantId, "EAM_FACILITY_BOOKING_CANCEL", bookingId,
                "取消会议室预约 " + row.roomCode() + " " + row.bookingDate() + " "
                        + row.startTime() + "-" + row.endTime());
        return bookingDetail(bookingId);
    }

    // ---------------------------------------------------------------- 内部

    private void requireNoConflict(String tenantId, String meetingRoomId, LocalDate bookingDate,
                                   LocalTime start, LocalTime end) {
        List<Map<String, Object>> conflicts = jdbc.query("""
                        SELECT id, title, start_time, end_time FROM eam_room_booking
                        WHERE tenant_id = ? AND meeting_room_id = ? AND booking_date = ?
                          AND status = 'BOOKED' AND start_time < ? AND end_time > ?
                        ORDER BY start_time
                        """, (rs, index) -> {
                    Map<String, Object> conflict = new LinkedHashMap<>();
                    conflict.put("id", rs.getString("id"));
                    conflict.put("title", rs.getString("title"));
                    conflict.put("start", rs.getTime("start_time").toLocalTime());
                    conflict.put("end", rs.getTime("end_time").toLocalTime());
                    return conflict;
                }, tenantId, meetingRoomId, bookingDate, end, start);
        if (!conflicts.isEmpty()) {
            Map<String, Object> first = conflicts.get(0);
            throw EamSupport.conflict("该时段与已有预约冲突：" + first.get("title") + " "
                    + first.get("start") + "-" + first.get("end") + "，请调整时间或更换会议室");
        }
    }

    private String publish(String tenantId, String bookingId, MeetingRoomRow room, String title,
                           BookingRequest request, LocalDate bookingDate, LocalTime start,
                           LocalTime end, int attendeeCount, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("bookingId", bookingId);
        payload.put("meetingRoomId", room.id());
        payload.put("roomCode", room.code());
        payload.put("roomName", room.name());
        payload.put("tenantId", tenantId);
        payload.put("buildingId", room.buildingId());
        payload.put("floorId", room.floorId());
        payload.put("title", title);
        payload.put("organizerId", EamSupport.trimToNull(request.organizerId()));
        payload.put("organizerName", EamSupport.trimToNull(request.organizerName()));
        payload.put("departmentName", EamFacilitySupport.optionalText(request.departmentName(), 64,
                "预订部门"));
        payload.put("bookingDate", bookingDate.toString());
        payload.put("startTime", start.toString());
        payload.put("endTime", end.toString());
        payload.put("attendeeCount", attendeeCount);
        payload.put("bookedAt", now.toInstant().toString());
        return eventPublisher.publish(EamTopics.FACILITY_BOOKED, EamTopics.FACILITY_BOOKED,
                payload);
    }

    private BookingRow requireBooking(String tenantId, String bookingId) {
        return jdbc.query("""
                        SELECT id, meeting_room_id, room_code, room_name, building_id, floor_id,
                               title, organizer_id, organizer_name, department_name, booking_date,
                               start_time, end_time, attendee_count, status, event_id,
                               cancel_reason, remark, created_at, updated_at
                        FROM eam_room_booking WHERE tenant_id = ? AND id = ?
                        """, EamFacilityRepository.BOOKING_MAPPER, tenantId, bookingId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("预约不存在或不属于当前租户：" + bookingId));
    }

    private MeetingRoom requireMeetingRoomView(String tenantId, String meetingRoomId) {
        return toMeetingRoom(requireMeetingRoom(tenantId, meetingRoomId));
    }

    private MeetingRoomRow requireMeetingRoom(String tenantId, String meetingRoomId) {
        return jdbc.query("""
                        SELECT m.id, m.building_id, b.name AS building_name, m.floor_id,
                               f.name AS floor_name, m.room_id, m.code, m.name, m.capacity,
                               m.equipment, m.open_time, m.close_time, m.min_duration_minutes,
                               m.max_duration_minutes, m.advance_days, m.allow_weekend, m.status,
                               m.remark, m.created_at, m.updated_at
                        FROM eam_meeting_room m
                        JOIN eam_building b ON b.id = m.building_id AND b.tenant_id = m.tenant_id
                        JOIN eam_floor f ON f.id = m.floor_id AND f.tenant_id = m.tenant_id
                        WHERE m.tenant_id = ? AND m.id = ?
                        """, EamFacilityRepository.MEETING_ROOM_MAPPER, tenantId, meetingRoomId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound(
                        "会议室不存在或不属于当前租户：" + meetingRoomId));
    }

    private void requireBuildingFloor(String tenantId, String buildingId, String floorId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_floor
                WHERE tenant_id = ? AND building_id = ? AND id = ?
                """, Integer.class, tenantId, buildingId, floorId);
        if (count == null || count == 0) {
            throw ApiException.badRequest("楼层不属于所选楼宇或不存在");
        }
    }

    private MeetingRoom toMeetingRoom(MeetingRoomRow row) {
        return new MeetingRoom(row.id(), row.buildingId(), row.buildingName(), row.floorId(),
                row.floorName(), row.roomId(), row.code(), row.name(), row.capacity(),
                row.equipment(), EamFacilitySupport.timeText(row.openTime()),
                EamFacilitySupport.timeText(row.closeTime()), row.minDurationMinutes(),
                row.maxDurationMinutes(), row.advanceDays(), row.allowWeekend(), row.status(),
                row.remark(), EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    private Booking toBooking(BookingRow row) {
        return new Booking(row.id(), row.meetingRoomId(), row.roomCode(), row.roomName(),
                row.buildingId(), row.floorId(), row.title(), row.organizerId(),
                row.organizerName(), row.departmentName(),
                EamFacilitySupport.dateText(row.bookingDate()),
                EamFacilitySupport.timeText(row.startTime()),
                EamFacilitySupport.timeText(row.endTime()), row.attendeeCount(), row.status(),
                EamFacilitySupport.bookingStatusLabel(row.status()), row.eventId(),
                row.cancelReason(), row.remark(), EamSupport.iso(row.createdAt()),
                EamSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_facility",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
