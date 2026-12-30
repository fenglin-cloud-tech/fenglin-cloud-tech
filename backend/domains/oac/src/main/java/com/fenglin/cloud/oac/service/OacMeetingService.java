package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacRepository;
import com.fenglin.cloud.oac.dao.OacRepository.MeetingRow;
import com.fenglin.cloud.oac.dao.OacRepository.MinutesRow;
import com.fenglin.cloud.oac.dao.OacRepository.RoomRow;
import com.fenglin.cloud.oac.dto.OacDtos.Meeting;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingPage;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingRequest;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingRoom;
import com.fenglin.cloud.oac.dto.OacDtos.MeetingRoomRequest;
import com.fenglin.cloud.oac.dto.OacDtos.Minutes;
import com.fenglin.cloud.oac.dto.OacDtos.MinutesRequest;
import com.fenglin.cloud.oac.dto.OacDtos.Participant;
import com.fenglin.cloud.oac.dto.OacDtos.ParticipantRequest;
import com.fenglin.cloud.oac.event.OacTopics;

/**
 * 会议：会议室、预约、参会人、纪要与提醒。
 * 同一会议室的时间区间重叠视为冲突（边界相接不算冲突），取消后可重新预约该时段。
 */
@Service
public class OacMeetingService {

    private static final String MEETING_COLUMNS = """
            m.id, m.title, m.room_id, m.room_name, m.organizer_id, m.organizer_name,
            m.start_time, m.end_time, m.status, m.agenda, m.reminder_minutes, m.created_at,
            m.updated_at,
            EXISTS (SELECT 1 FROM oac_meeting_minutes mm
                     WHERE mm.tenant_id = m.tenant_id AND mm.meeting_id = m.id) AS has_minutes
            """;

    private static final RowMapper<MeetingRow> MEETING_WITH_MINUTES = (rs, index) ->
            new MeetingRow(rs.getString("id"), rs.getString("title"), rs.getString("room_id"),
                    rs.getString("room_name"), rs.getString("organizer_id"),
                    rs.getString("organizer_name"),
                    OacSupport.iso(rs.getTimestamp("start_time")),
                    OacSupport.iso(rs.getTimestamp("end_time")), rs.getString("status"),
                    rs.getString("agenda"), rs.getInt("reminder_minutes"),
                    rs.getBoolean("has_minutes"),
                    OacSupport.iso(rs.getTimestamp("created_at")),
                    OacSupport.iso(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAudit audit;

    public OacMeetingService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                             OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 会议室

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<MeetingRoom> rooms() {
        String tenantId = OacSupport.requireTenant();
        return jdbc.query("SELECT id, code, name, location, capacity, equipment, status"
                        + " FROM oac_meeting_room WHERE tenant_id = ? ORDER BY code",
                OacRepository.ROOM_MAPPER, tenantId).stream()
                .map(this::room)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public MeetingRoom createRoom(MeetingRoomRequest request) {
        String tenantId = OacSupport.requireTenant();
        String id = OacSupport.id("room");
        String code = OacSupport.requireText(request.code(), "会议室编码", 32).toUpperCase();
        String name = OacSupport.requireText(request.name(), "会议室名称", 128);
        jdbc.update("""
                INSERT INTO oac_meeting_room (id, tenant_id, code, name, location, capacity,
                    equipment, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, code, name,
                OacSupport.optionalText(request.location(), 200, "位置"),
                OacSupport.intValue(request.capacity(), 10, "capacity", 1, 1000),
                OacSupport.optionalText(request.equipment(), 200, "设备"),
                OacSupport.enumValue(request.status(), Set.of("ACTIVE", "INACTIVE"), "status",
                        "ACTIVE"), Timestamp.from(Instant.now()));
        audit.record("OAC_MEETING_ROOM_CREATE", "oac_meeting_room", id,
                "新建会议室：" + code + " " + name);
        return rooms().stream().filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("会议室创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 预约

    public MeetingPage list(String roomId, String status, String dateFrom, String dateTo, String page,
                            String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE m.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(roomId) != null) {
            where.append(" AND m.room_id = ?");
            args.add(roomId.trim());
        }
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND m.status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.MEETING_STATUSES, "status", null));
        }
        LocalDate from = OacSupport.dateOrNull(dateFrom, "dateFrom");
        if (from != null) {
            where.append(" AND m.start_time >= ?");
            args.add(Timestamp.valueOf(from.atStartOfDay()));
        }
        LocalDate to = OacSupport.dateOrNull(dateTo, "dateTo");
        if (to != null) {
            where.append(" AND m.start_time < ?");
            args.add(Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_meeting m" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Meeting> items = jdbc.query("SELECT " + MEETING_COLUMNS + " FROM oac_meeting m"
                        + where + " ORDER BY m.start_time LIMIT ? OFFSET ?", MEETING_WITH_MINUTES,
                        pageArgs.toArray()).stream()
                .map(row -> meeting(tenantId, row))
                .toList();
        return new MeetingPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理明细，入参依次为meetingId 入参。
     *
     * @param meetingId meetingId 入参
     *
     * @return 明细
     */
    public Meeting detail(String meetingId) {
        String tenantId = OacSupport.requireTenant();
        return meeting(tenantId, require(tenantId, meetingId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Meeting create(MeetingRequest request) {
        String tenantId = OacSupport.requireTenant();
        RoomRow room = requireRoom(tenantId, request.roomId());
        if (!"ACTIVE".equals(room.status())) {
            throw ApiException.badRequest("会议室已停用：" + room.name());
        }
        LocalDateTime start = OacSupport.dateTime(request.startTime(), "开始时间");
        LocalDateTime end = OacSupport.dateTime(request.endTime(), "结束时间");
        requireTimeRange(start, end);
        requireNoConflict(tenantId, room.id(), start, end, null);
        String id = OacSupport.id("meet");
        String title = OacSupport.requireText(request.title(), "会议主题", 200);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_meeting (id, tenant_id, title, room_id, room_name, organizer_id,
                    organizer_name, start_time, end_time, status, agenda, reminder_minutes,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'BOOKED', ?, ?, ?, ?)
                """, id, tenantId, title,
                room.id(), room.name(), OacSupport.operatorId(), OacSupport.operatorName(),
                OacSupport.timestamp(start), OacSupport.timestamp(end),
                OacSupport.optionalText(request.agenda(), 2000, "会议议程"),
                OacSupport.intValue(request.reminderMinutes(), 15, "reminderMinutes", 0, 1440),
                now, now);
        List<Participant> participants = saveParticipants(tenantId, id, request.participants());
        publishCreated(tenantId, id, room, start, end, participants);
        audit.record("OAC_MEETING_CREATE", "oac_meeting", id,
                "预约会议：" + title + "，会议室：" + room.name());
        return meeting(tenantId, require(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为meetingId 入参、请求体。
     *
     * @param meetingId meetingId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Meeting update(String meetingId, MeetingRequest request) {
        String tenantId = OacSupport.requireTenant();
        MeetingRow current = require(tenantId, meetingId);
        if (OacSupport.MEETING_CANCELLED.equals(current.status())) {
            throw OacSupport.conflict("已取消的会议不可修改");
        }
        RoomRow room = request.roomId() == null ? null : requireRoom(tenantId, request.roomId());
        LocalDateTime start = request.startTime() == null ? null
                : OacSupport.dateTime(request.startTime(), "开始时间");
        LocalDateTime end = request.endTime() == null ? null
                : OacSupport.dateTime(request.endTime(), "结束时间");
        LocalDateTime resolvedStart = start == null
                ? OacSupport.dateTime(current.startTime(), "开始时间") : start;
        LocalDateTime resolvedEnd = end == null
                ? OacSupport.dateTime(current.endTime(), "结束时间") : end;
        requireTimeRange(resolvedStart, resolvedEnd);
        requireNoConflict(tenantId, room == null ? current.roomId() : room.id(), resolvedStart,
                resolvedEnd, meetingId);
        String title = request.title() == null ? current.title()
                : OacSupport.requireText(request.title(), "会议主题", 200);
        jdbc.update("""
                UPDATE oac_meeting
                   SET title = ?, room_id = ?, room_name = ?, start_time = ?, end_time = ?,
                       agenda = ?, reminder_minutes = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, title,
                room == null ? current.roomId() : room.id(),
                room == null ? current.roomName() : room.name(),
                OacSupport.timestamp(resolvedStart), OacSupport.timestamp(resolvedEnd),
                request.agenda() == null ? current.agenda()
                        : OacSupport.optionalText(request.agenda(), 2000, "会议议程"),
                request.reminderMinutes() == null ? current.reminderMinutes()
                        : OacSupport.intValue(request.reminderMinutes(), 15, "reminderMinutes",
                        0, 1440),
                Timestamp.from(Instant.now()), tenantId, meetingId);
        if (request.participants() != null) {
            jdbc.update("DELETE FROM oac_meeting_participant"
                    + " WHERE tenant_id = ? AND meeting_id = ?", tenantId, meetingId);
            saveParticipants(tenantId, meetingId, request.participants());
        }
        audit.record("OAC_MEETING_UPDATE", "oac_meeting", meetingId, "更新会议：" + title);
        return meeting(tenantId, require(tenantId, meetingId));
    }

    /**
     * 取消相关数据，入参依次为meetingId 入参。
     *
     * @param meetingId meetingId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Meeting cancel(String meetingId) {
        String tenantId = OacSupport.requireTenant();
        MeetingRow current = require(tenantId, meetingId);
        if (!OacSupport.MEETING_BOOKED.equals(current.status())) {
            throw OacSupport.conflict("只有已预约的会议可以取消，当前状态："
                    + OacSupport.meetingStatusLabel(current.status()));
        }
        jdbc.update("UPDATE oac_meeting SET status = 'CANCELLED', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", Timestamp.from(Instant.now()), tenantId,
                meetingId);
        audit.record("OAC_MEETING_CANCEL", "oac_meeting", meetingId,
                "取消会议：" + current.title());
        return meeting(tenantId, require(tenantId, meetingId));
    }

    // ---------------------------------------------------------------- 纪要

    /**
     * 处理相关数据，入参依次为meetingId 入参。
     *
     * @param meetingId meetingId 入参
     *
     * @return 相关数据
     */
    public Minutes minutes(String meetingId) {
        String tenantId = OacSupport.requireTenant();
        require(tenantId, meetingId);
        MinutesRow row = findMinutes(tenantId, meetingId);
        if (row == null) {
            throw ApiException.notFound("会议纪要尚未创建：" + meetingId);
        }
        return minutesDto(row);
    }

    /**
     * 保存相关数据，入参依次为meetingId 入参、请求体。
     *
     * @param meetingId meetingId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Minutes saveMinutes(String meetingId, MinutesRequest request) {
        String tenantId = OacSupport.requireTenant();
        MeetingRow meeting = require(tenantId, meetingId);
        String content = OacSupport.requireText(request.content(), "纪要内容", 8000);
        Timestamp now = Timestamp.from(Instant.now());
        MinutesRow existing = findMinutes(tenantId, meetingId);
        if (existing == null) {
            jdbc.update("""
                    INSERT INTO oac_meeting_minutes (id, tenant_id, meeting_id, content,
                        recorder_id, recorder_name, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, OacSupport.id("min"), tenantId, meetingId, content,
                    OacSupport.operatorId(), OacSupport.operatorName(), now, now);
        } else {
            jdbc.update("""
                    UPDATE oac_meeting_minutes SET content = ?, recorder_id = ?,
                        recorder_name = ?, updated_at = ?
                    WHERE tenant_id = ? AND meeting_id = ?
                    """, content, OacSupport.operatorId(), OacSupport.operatorName(), now,
                    tenantId, meetingId);
        }
        audit.record("OAC_MEETING_MINUTES_SAVE", "oac_meeting", meetingId,
                "撰写会议纪要：" + meeting.title());
        return minutesDto(findMinutes(tenantId, meetingId));
    }

    // ---------------------------------------------------------------- 提醒

    /**
     * 处理相关数据，入参依次为withinMinutes 入参。
     *
     * @param withinMinutes withinMinutes 入参
     *
     * @return 相关数据
     */
    public List<Meeting> reminders(int withinMinutes) {
        String tenantId = OacSupport.requireTenant();
        int window = withinMinutes < 0 || withinMinutes > 10080 ? 1440 : withinMinutes;
        Timestamp now = Timestamp.from(Instant.now());
        return jdbc.query("SELECT " + MEETING_COLUMNS + " FROM oac_meeting m"
                        + " WHERE m.tenant_id = ? AND m.status = 'BOOKED'"
                        + " AND m.start_time >= ? AND m.start_time <= ?"
                        + " ORDER BY m.start_time",
                MEETING_WITH_MINUTES, tenantId, now,
                Timestamp.valueOf(LocalDateTime.now().plusMinutes(window))).stream()
                .map(row -> meeting(tenantId, row))
                .toList();
    }

    // ---------------------------------------------------------------- 内部方法

    private MeetingRow require(String tenantId, String meetingId) {
        return jdbc.query("SELECT " + MEETING_COLUMNS + " FROM oac_meeting m"
                                + " WHERE m.tenant_id = ? AND m.id = ?",
                        MEETING_WITH_MINUTES, tenantId, meetingId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("会议不存在：" + meetingId));
    }

    private RoomRow requireRoom(String tenantId, String roomId) {
        String resolved = OacSupport.requireText(roomId, "会议室");
        return jdbc.query("SELECT id, code, name, location, capacity, equipment, status"
                                + " FROM oac_meeting_room WHERE tenant_id = ? AND id = ?",
                        OacRepository.ROOM_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("会议室不存在：" + resolved));
    }

    private void requireTimeRange(LocalDateTime start, LocalDateTime end) {
        if (!end.isAfter(start)) {
            throw ApiException.badRequest("会议结束时间必须晚于开始时间");
        }
    }

    private void requireNoConflict(String tenantId, String roomId, LocalDateTime start,
                                   LocalDateTime end, String excludeMeetingId) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, title FROM oac_meeting
                WHERE tenant_id = ? AND room_id = ? AND status <> 'CANCELLED'
                  AND start_time < ? AND end_time > ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(roomId);
        args.add(OacSupport.timestamp(end));
        args.add(OacSupport.timestamp(start));
        if (excludeMeetingId != null) {
            sql.append(" AND id <> ?");
            args.add(excludeMeetingId);
        }
        List<Map<String, Object>> conflicts = jdbc.query(sql.toString(),
                (rs, index) -> {
                    Map<String, Object> conflict = new LinkedHashMap<>();
                    conflict.put("id", rs.getString("id"));
                    conflict.put("title", rs.getString("title"));
                    return conflict;
                }, args.toArray());
        if (!conflicts.isEmpty()) {
            throw OacSupport.conflict("会议室在该时段已被占用："
                    + conflicts.get(0).get("title") + "，请调整时间或更换会议室");
        }
    }

    private List<Participant> saveParticipants(String tenantId, String meetingId,
                                               List<ParticipantRequest> requested) {
        Set<String> userIds = new LinkedHashSet<>();
        Map<String, String> names = new LinkedHashMap<>();
        userIds.add(OacSupport.operatorId());
        names.put(OacSupport.operatorId(), OacSupport.operatorName());
        if (requested != null) {
            for (ParticipantRequest participant : requested) {
                String userId = OacSupport.requireText(participant.userId(), "参会人");
                userIds.add(userId);
                String name = OacSupport.trimToNull(participant.userName());
                names.put(userId, name == null ? userId : name);
            }
        }
        for (String userId : userIds) {
            boolean organizer = userId.equals(OacSupport.operatorId());
            jdbc.update("""
                    INSERT INTO oac_meeting_participant (tenant_id, meeting_id, user_id, user_name,
                        role, attendance_status) VALUES (?, ?, ?, ?, ?, ?)
                    """, tenantId, meetingId, userId, names.get(userId),
                    organizer ? "ORGANIZER" : "ATTENDEE", organizer ? "ACCEPTED" : "INVITED");
        }
        return participants(tenantId, meetingId);
    }

    private List<Participant> participants(String tenantId, String meetingId) {
        return jdbc.query("""
                        SELECT user_id, user_name, role, attendance_status
                        FROM oac_meeting_participant
                        WHERE tenant_id = ? AND meeting_id = ?
                        ORDER BY CASE WHEN role = 'ORGANIZER' THEN 0 ELSE 1 END, user_id
                        """, OacRepository.PARTICIPANT_MAPPER, tenantId, meetingId).stream()
                .map(row -> new Participant(row.userId(), row.userName(), row.role(),
                        row.attendanceStatus()))
                .toList();
    }

    private MinutesRow findMinutes(String tenantId, String meetingId) {
        return jdbc.query("""
                        SELECT id, meeting_id, content, recorder_id, recorder_name, created_at,
                               updated_at
                        FROM oac_meeting_minutes
                        WHERE tenant_id = ? AND meeting_id = ?
                        """, OacRepository.MINUTES_MAPPER, tenantId, meetingId).stream().findFirst()
                .orElse(null);
    }

    private Meeting meeting(String tenantId, MeetingRow row) {
        return new Meeting(row.id(), row.title(), row.roomId(), row.roomName(), row.organizerId(),
                row.organizerName(), row.startTime(), row.endTime(), row.status(),
                OacSupport.meetingStatusLabel(row.status()), row.agenda(), row.reminderMinutes(),
                row.hasMinutes(), participants(tenantId, row.id()), row.createdAt(),
                row.updatedAt());
    }

    private Minutes minutesDto(MinutesRow row) {
        return new Minutes(row.id(), row.meetingId(), row.content(), row.recorderId(),
                row.recorderName(), row.createdAt(), row.updatedAt());
    }

    private MeetingRoom room(RoomRow row) {
        return new MeetingRoom(row.id(), row.code(), row.name(), row.location(), row.capacity(),
                row.equipment(), row.status());
    }

    private void publishCreated(String tenantId, String meetingId, RoomRow room,
                                LocalDateTime start, LocalDateTime end,
                                List<Participant> participants) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("meetingId", meetingId);
        payload.put("tenantId", tenantId);
        payload.put("title", require(tenantId, meetingId).title());
        payload.put("roomId", room.id());
        payload.put("roomName", room.name());
        payload.put("organizerId", OacSupport.operatorId());
        payload.put("organizerName", OacSupport.operatorName());
        payload.put("startTime", start.toString());
        payload.put("endTime", end.toString());
        payload.put("participantIds", participants.stream().map(Participant::userId).toList());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(OacTopics.MEETING_CREATED, OacTopics.MEETING_CREATED, payload);
    }
}
