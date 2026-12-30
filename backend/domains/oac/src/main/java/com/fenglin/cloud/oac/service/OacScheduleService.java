package com.fenglin.cloud.oac.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.oac.dao.OacRepository;
import com.fenglin.cloud.oac.dao.OacRepository.ScheduleRow;
import com.fenglin.cloud.oac.dto.OacDtos.Schedule;
import com.fenglin.cloud.oac.dto.OacDtos.ScheduleRequest;

/**
 * 日程：个人日程仅本人可见可改，团队日程面向全员展示。
 */
@Service
public class OacScheduleService {

    private final JdbcTemplate jdbc;
    private final OacAudit audit;

    public OacScheduleService(JdbcTemplate jdbc, OacAudit audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    /**
     * 查询列表相关数据，入参依次为scope 入参、dateFrom 入参、dateTo 入参。
     *
     * @param scope scope 入参
     *
     * @param dateFrom dateFrom 入参
     *
     * @param dateTo dateTo 入参
     *
     * @return 相关数据
     */
    public List<Schedule> list(String scope, String dateFrom, String dateTo) {
        String tenantId = OacSupport.requireTenant();
        String userId = OacSupport.operatorId();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        String resolved = OacSupport.trimToNull(scope);
        if (resolved != null) {
            String type = OacSupport.enumValue(resolved, OacSupport.SCHEDULE_TYPES, "scope", null);
            where.append(" AND schedule_type = ?");
            args.add(type);
            if ("PERSONAL".equals(type)) {
                where.append(" AND owner_id = ?");
                args.add(userId);
            }
        } else {
            where.append(" AND (schedule_type = 'TEAM' OR owner_id = ?)");
            args.add(userId);
        }
        LocalDate from = OacSupport.dateOrNull(dateFrom, "dateFrom");
        if (from != null) {
            where.append(" AND start_time >= ?");
            args.add(Timestamp.valueOf(from.atStartOfDay()));
        }
        LocalDate to = OacSupport.dateOrNull(dateTo, "dateTo");
        if (to != null) {
            where.append(" AND start_time < ?");
            args.add(Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        }
        return jdbc.query("SELECT id, title, schedule_type, owner_id, owner_name, department_id,"
                        + " start_time, end_time, location, description, created_at, updated_at"
                        + " FROM oac_schedule" + where + " ORDER BY start_time",
                OacRepository.SCHEDULE_MAPPER, args.toArray()).stream()
                .map(this::dto)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Schedule create(ScheduleRequest request) {
        String tenantId = OacSupport.requireTenant();
        String type = OacSupport.enumValue(request.scheduleType(), OacSupport.SCHEDULE_TYPES,
                "scheduleType", "PERSONAL");
        String ownerId = OacSupport.trimToNull(request.ownerId());
        if (ownerId == null) {
            ownerId = OacSupport.operatorId();
        }
        String ownerName = OacSupport.trimToNull(request.ownerName());
        if (ownerName == null) {
            ownerName = ownerId.equals(OacSupport.operatorId()) ? OacSupport.operatorName()
                    : ownerId;
        }
        LocalDateTime start = OacSupport.dateTime(request.startTime(), "开始时间");
        LocalDateTime end = OacSupport.dateTime(request.endTime(), "结束时间");
        if (!end.isAfter(start)) {
            throw ApiException.badRequest("日程结束时间必须晚于开始时间");
        }
        String id = OacSupport.id("sch");
        String title = OacSupport.requireText(request.title(), "日程标题", 200);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO oac_schedule (id, tenant_id, title, schedule_type, owner_id,
                    owner_name, department_id, start_time, end_time, location, description,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, title, type,
                ownerId, ownerName, OacSupport.optionalText(request.departmentId(), 32,
                        "departmentId"), OacSupport.timestamp(start), OacSupport.timestamp(end),
                OacSupport.optionalText(request.location(), 200, "地点"),
                OacSupport.optionalText(request.description(), 1000, "说明"), now, now);
        audit.record("OAC_SCHEDULE_CREATE", "oac_schedule", id, "新建日程：" + title);
        return require(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为排班、请求体。
     *
     * @param scheduleId 排班
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Schedule update(String scheduleId, ScheduleRequest request) {
        String tenantId = OacSupport.requireTenant();
        ScheduleRow current = requireRow(tenantId, scheduleId);
        if (!OacSupport.isPlatformAdmin()
                && !current.ownerId().equals(OacSupport.operatorId())
                && !OacSupport.canWrite("oac:meeting:write")) {
            throw ApiException.forbidden("只能修改本人或有权管理的日程");
        }
        String type = request.scheduleType() == null ? current.scheduleType()
                : OacSupport.enumValue(request.scheduleType(), OacSupport.SCHEDULE_TYPES,
                        "scheduleType", null);
        LocalDateTime start = request.startTime() == null ? null
                : OacSupport.dateTime(request.startTime(), "开始时间");
        LocalDateTime end = request.endTime() == null ? null
                : OacSupport.dateTime(request.endTime(), "结束时间");
        LocalDateTime resolvedStart = start == null
                ? OacSupport.dateTime(current.startTime(), "开始时间") : start;
        LocalDateTime resolvedEnd = end == null
                ? OacSupport.dateTime(current.endTime(), "结束时间") : end;
        if (!resolvedEnd.isAfter(resolvedStart)) {
            throw ApiException.badRequest("日程结束时间必须晚于开始时间");
        }
        String title = request.title() == null ? current.title()
                : OacSupport.requireText(request.title(), "日程标题", 200);
        jdbc.update("""
                UPDATE oac_schedule
                   SET title = ?, schedule_type = ?, owner_id = ?, owner_name = ?,
                       department_id = ?, start_time = ?, end_time = ?, location = ?,
                       description = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, title,
                type,
                request.ownerId() == null ? current.ownerId() : request.ownerId(),
                request.ownerName() == null ? current.ownerName() : request.ownerName(),
                request.departmentId() == null ? current.departmentId() : request.departmentId(),
                OacSupport.timestamp(resolvedStart), OacSupport.timestamp(resolvedEnd),
                request.location() == null ? current.location()
                        : OacSupport.optionalText(request.location(), 200, "地点"),
                request.description() == null ? current.description()
                        : OacSupport.optionalText(request.description(), 1000, "说明"),
                Timestamp.from(Instant.now()), tenantId, scheduleId);
        audit.record("OAC_SCHEDULE_UPDATE", "oac_schedule", scheduleId, "更新日程：" + title);
        return require(tenantId, scheduleId);
    }

    private Schedule require(String tenantId, String scheduleId) {
        return dto(requireRow(tenantId, scheduleId));
    }

    private ScheduleRow requireRow(String tenantId, String scheduleId) {
        return jdbc.query("SELECT id, title, schedule_type, owner_id, owner_name, department_id,"
                                + " start_time, end_time, location, description, created_at,"
                                + " updated_at FROM oac_schedule WHERE tenant_id = ? AND id = ?",
                        OacRepository.SCHEDULE_MAPPER, tenantId, scheduleId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("日程不存在：" + scheduleId));
    }

    private Schedule dto(ScheduleRow row) {
        return new Schedule(row.id(), row.title(), row.scheduleType(), row.ownerId(),
                row.ownerName(), row.departmentId(), row.startTime(), row.endTime(),
                row.location(), row.description(), row.createdAt(), row.updatedAt());
    }
}
