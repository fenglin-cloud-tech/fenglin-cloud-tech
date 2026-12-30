package com.fenglin.cloud.eam.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.dao.EamFacilityRepository;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.VisitorRow;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CancelRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CheckInRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Visitor;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.VisitorPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.VisitorRequest;
import com.fenglin.cloud.eam.event.EamTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 访客预约与登记放行：预约 → 登记发证 → 闸机放行 → 离场，形成完整访客轨迹。
 *
 * <p>放行时在同一事务内写入通行记录并发布 {@code fl.eam.visitor.checked_in.v1}，
 * 重复放行被拒绝，保证事件与通行记录均只落一条。</p>
 */
@Service
public class EamVisitorService {

    private static final Set<String> VISITOR_STATUSES = Set.of("PENDING", "REGISTERED",
            "CHECKED_IN", "CHECKED_OUT", "CANCELLED");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final EamAccessService accessService;
    private final AuditClient auditClient;

    public EamVisitorService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                             EamAccessService accessService, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.accessService = accessService;
        this.auditClient = auditClient;
    }

    public VisitorPage visitors(String keyword, String status, String date, String page,
                                String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE v.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(v.visit_no) LIKE ? OR LOWER(v.visitor_name) LIKE ?"
                    + " OR LOWER(v.visitor_company) LIKE ? OR LOWER(v.host_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND v.status = ?");
            args.add(EamSupport.enumValue(status, VISITOR_STATUSES, "访客状态", null));
        }
        if (date != null && !date.isBlank()) {
            where.append(" AND CAST(v.scheduled_start AS DATE) = ?");
            args.add(EamFacilitySupport.dateOrNull(date, "来访日期"));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_visitor v" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Visitor> items = jdbc.query("""
                        SELECT v.id, v.visit_no, v.visitor_name, v.visitor_phone, v.visitor_company,
                               v.host_id, v.host_name, v.host_department, v.purpose, v.building_id,
                               b.name AS building_name, v.floor_id, f.name AS floor_name,
                               v.room_id, v.scheduled_start, v.scheduled_end, v.status, v.badge_no,
                               v.checked_in_at, v.checked_out_at, v.event_id, v.remark,
                               v.created_at, v.updated_at
                        FROM eam_visitor v
                        LEFT JOIN eam_building b
                               ON b.id = v.building_id AND b.tenant_id = v.tenant_id
                        LEFT JOIN eam_floor f ON f.id = v.floor_id AND f.tenant_id = v.tenant_id
                        """ + where + " ORDER BY v.scheduled_start DESC LIMIT ? OFFSET ?",
                EamFacilityRepository.VISITOR_MAPPER, pageArgs.toArray()).stream()
                .map(this::toVisitor).toList();
        return new VisitorPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    public Visitor visitor(String visitorId) {
        String tenantId = EamSupport.requireTenant();
        return toVisitor(require(tenantId, visitorId));
    }

    /** 指定状态的访客（如已放行），供设施总览使用。 */
    public List<Visitor> byStatus(String status, int limit) {
        String tenantId = EamSupport.requireTenant();
        return jdbc.query("""
                        SELECT v.id, v.visit_no, v.visitor_name, v.visitor_phone, v.visitor_company,
                               v.host_id, v.host_name, v.host_department, v.purpose, v.building_id,
                               b.name AS building_name, v.floor_id, f.name AS floor_name,
                               v.room_id, v.scheduled_start, v.scheduled_end, v.status, v.badge_no,
                               v.checked_in_at, v.checked_out_at, v.event_id, v.remark,
                               v.created_at, v.updated_at
                        FROM eam_visitor v
                        LEFT JOIN eam_building b
                               ON b.id = v.building_id AND b.tenant_id = v.tenant_id
                        LEFT JOIN eam_floor f ON f.id = v.floor_id AND f.tenant_id = v.tenant_id
                        WHERE v.tenant_id = ? AND v.status = ?
                        ORDER BY v.scheduled_start DESC LIMIT ?
                        """, EamFacilityRepository.VISITOR_MAPPER, tenantId, status, limit).stream()
                .map(this::toVisitor).toList();
    }

    /** 指定日期的访客数（不含已取消）。 */
    public int countOn(LocalDate date) {
        String tenantId = EamSupport.requireTenant();
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_visitor
                WHERE tenant_id = ? AND CAST(scheduled_start AS DATE) = ? AND status <> 'CANCELLED'
                """, Integer.class, tenantId, date);
        return count == null ? 0 : count;
    }

    /**
     * 统计相关数据，入参依次为状态。
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int countByStatus(String status) {
        String tenantId = EamSupport.requireTenant();
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM eam_visitor WHERE tenant_id = ? AND status = ?",
                Integer.class, tenantId, status);
        return count == null ? 0 : count;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor create(VisitorRequest request) {
        String tenantId = EamSupport.requireTenant();
        String visitorName = EamSupport.requireText(request.visitorName(), "访客姓名");
        LocalDateTime scheduledStart = EamFacilitySupport.dateTime(request.scheduledStart(),
                "计划到访时间");
        LocalDateTime scheduledEnd = EamFacilitySupport.dateTime(request.scheduledEnd(),
                "计划离开时间");
        if (!scheduledEnd.isAfter(scheduledStart)) {
            throw ApiException.badRequest("计划离开时间必须晚于计划到访时间");
        }
        String id = EamSupport.id("vis");
        String visitNo = nextVisitNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO eam_visitor (id, tenant_id, visit_no, visitor_name, visitor_phone,
                    visitor_company, host_id, host_name, host_department, purpose, building_id,
                    floor_id, room_id, scheduled_start, scheduled_end, status, badge_no,
                    checked_in_at, checked_out_at, event_id, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', NULL, NULL, NULL,
                    NULL, ?, ?, ?)
                """, id, tenantId, visitNo, visitorName,
                EamFacilitySupport.optionalText(request.visitorPhone(), 32, "访客电话"),
                EamFacilitySupport.optionalText(request.visitorCompany(), 128, "访客单位"),
                EamSupport.trimToNull(request.hostId()),
                EamFacilitySupport.optionalText(request.hostName(), 64, "接待人"),
                EamFacilitySupport.optionalText(request.hostDepartment(), 64, "接待部门"),
                EamFacilitySupport.optionalText(request.purpose(), 200, "来访事由"),
                EamSupport.trimToNull(request.buildingId()), EamSupport.trimToNull(request.floorId()),
                EamSupport.trimToNull(request.roomId()), scheduledStart, scheduledEnd,
                EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit(tenantId, "EAM_FACILITY_VISITOR_CREATE", id,
                "访客预约 " + visitNo + " " + visitorName);
        return visitor(id);
    }

    /**
     * 登记相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor register(String visitorId) {
        String tenantId = EamSupport.requireTenant();
        VisitorRow row = require(tenantId, visitorId);
        if (!"PENDING".equals(row.status())) {
            throw EamSupport.conflict("只有待登记的访客可以登记，当前状态："
                    + EamFacilitySupport.visitorStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        String badgeNo = "B-" + row.visitNo().substring(Math.max(0, row.visitNo().length() - 4));
        jdbc.update("""
                UPDATE eam_visitor SET status = 'REGISTERED', badge_no = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, badgeNo, now, tenantId, visitorId);
        audit(tenantId, "EAM_FACILITY_VISITOR_REGISTER", visitorId,
                "访客登记 " + row.visitNo() + "，证件号 " + badgeNo);
        return visitor(visitorId);
    }

    /**
     * 校验相关数据，入参依次为visitorId 入参、请求体。
     *
     * @param visitorId visitorId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor checkIn(String visitorId, CheckInRequest request) {
        String tenantId = EamSupport.requireTenant();
        VisitorRow row = require(tenantId, visitorId);
        if (!"REGISTERED".equals(row.status())) {
            throw EamSupport.conflict("只有已登记的访客可以放行，当前状态："
                    + EamFacilitySupport.visitorStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_visitor SET status = 'CHECKED_IN', checked_in_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'REGISTERED'
                """, now, now, tenantId, visitorId);
        String eventId = publish(tenantId, row, now);
        jdbc.update("UPDATE eam_visitor SET event_id = ? WHERE tenant_id = ? AND id = ?",
                eventId, tenantId, visitorId);
        String deviceId = request == null ? null : request.deviceId();
        accessService.recordVisitorGate(tenantId, row, deviceId);
        audit(tenantId, "EAM_FACILITY_VISITOR_CHECK_IN", visitorId,
                "访客放行 " + row.visitNo() + " " + row.visitorName() + "，事件=" + eventId);
        return visitor(visitorId);
    }

    /**
     * 校验相关数据，入参依次为visitorId 入参。
     *
     * @param visitorId visitorId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor checkOut(String visitorId) {
        String tenantId = EamSupport.requireTenant();
        VisitorRow row = require(tenantId, visitorId);
        if (!"CHECKED_IN".equals(row.status())) {
            throw EamSupport.conflict("只有已放行的访客可以离场，当前状态："
                    + EamFacilitySupport.visitorStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_visitor SET status = 'CHECKED_OUT', checked_out_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, visitorId);
        audit(tenantId, "EAM_FACILITY_VISITOR_CHECK_OUT", visitorId,
                "访客离场 " + row.visitNo());
        return visitor(visitorId);
    }

    /**
     * 取消相关数据，入参依次为visitorId 入参、请求体。
     *
     * @param visitorId visitorId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Visitor cancel(String visitorId, CancelRequest request) {
        String tenantId = EamSupport.requireTenant();
        VisitorRow row = require(tenantId, visitorId);
        if (!"PENDING".equals(row.status()) && !"REGISTERED".equals(row.status())) {
            throw EamSupport.conflict("当前状态不可取消："
                    + EamFacilitySupport.visitorStatusLabel(row.status()));
        }
        String reason = request == null ? null
                : EamFacilitySupport.optionalText(request.reason(), 200, "取消原因");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_visitor SET status = 'CANCELLED', remark = COALESCE(?, remark),
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, reason, now, tenantId, visitorId);
        audit(tenantId, "EAM_FACILITY_VISITOR_CANCEL", visitorId,
                "取消访客预约 " + row.visitNo());
        return visitor(visitorId);
    }

    // ---------------------------------------------------------------- 内部

    private String publish(String tenantId, VisitorRow visitor, Timestamp checkedInAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("visitorId", visitor.id());
        payload.put("visitNo", visitor.visitNo());
        payload.put("tenantId", tenantId);
        payload.put("visitorName", visitor.visitorName());
        payload.put("visitorCompany", visitor.visitorCompany());
        payload.put("visitorPhone", visitor.visitorPhone());
        payload.put("hostId", visitor.hostId());
        payload.put("hostName", visitor.hostName());
        payload.put("hostDepartment", visitor.hostDepartment());
        payload.put("buildingId", visitor.buildingId());
        payload.put("floorId", visitor.floorId());
        payload.put("roomId", visitor.roomId());
        payload.put("purpose", visitor.purpose());
        payload.put("badgeNo", visitor.badgeNo());
        payload.put("scheduledStart", EamFacilitySupport.dateTimeText(visitor.scheduledStart()));
        payload.put("scheduledEnd", EamFacilitySupport.dateTimeText(visitor.scheduledEnd()));
        payload.put("checkedInAt", checkedInAt.toInstant().toString());
        payload.put("operator", EamSupport.operatorName());
        return eventPublisher.publish(EamTopics.VISITOR_CHECKED_IN, EamTopics.VISITOR_CHECKED_IN,
                payload);
    }

    private String nextVisitNo(String tenantId) {
        int year = LocalDate.now().getYear();
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_visitor
                WHERE tenant_id = ? AND visit_no LIKE ?
                """, Integer.class, tenantId, "VS-" + year + "-%");
        return String.format("VS-%d-%04d", year, (count == null ? 0 : count) + 1);
    }

    private VisitorRow require(String tenantId, String visitorId) {
        return jdbc.query("""
                        SELECT v.id, v.visit_no, v.visitor_name, v.visitor_phone, v.visitor_company,
                               v.host_id, v.host_name, v.host_department, v.purpose, v.building_id,
                               b.name AS building_name, v.floor_id, f.name AS floor_name,
                               v.room_id, v.scheduled_start, v.scheduled_end, v.status, v.badge_no,
                               v.checked_in_at, v.checked_out_at, v.event_id, v.remark,
                               v.created_at, v.updated_at
                        FROM eam_visitor v
                        LEFT JOIN eam_building b
                               ON b.id = v.building_id AND b.tenant_id = v.tenant_id
                        LEFT JOIN eam_floor f ON f.id = v.floor_id AND f.tenant_id = v.tenant_id
                        WHERE v.tenant_id = ? AND v.id = ?
                        """, EamFacilityRepository.VISITOR_MAPPER, tenantId, visitorId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("访客不存在或不属于当前租户：" + visitorId));
    }

    private Visitor toVisitor(VisitorRow row) {
        return new Visitor(row.id(), row.visitNo(), row.visitorName(), row.visitorPhone(),
                row.visitorCompany(), row.hostId(), row.hostName(), row.hostDepartment(),
                row.purpose(), row.buildingId(), row.buildingName(), row.floorId(),
                row.floorName(), row.roomId(),
                EamFacilitySupport.dateTimeText(row.scheduledStart()),
                EamFacilitySupport.dateTimeText(row.scheduledEnd()), row.status(),
                EamFacilitySupport.visitorStatusLabel(row.status()), row.badgeNo(),
                EamFacilitySupport.dateTimeText(row.checkedInAt()),
                EamFacilitySupport.dateTimeText(row.checkedOutAt()), row.eventId(), row.remark(),
                EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_facility",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
