package com.fenglin.cloud.hcm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 考勤与排班数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 */
@Repository
public class AttRepository {

    private static final String SHIFT_COLUMNS = """
            id, tenant_id, code, name, start_time, end_time, break_minutes, flex_minutes,
            late_grace_minutes, early_grace_minutes, status
            """;

    private static final String TEMPLATE_COLUMNS = """
            id, tenant_id, code, name, shift_id, workdays, status
            """;

    private static final String SCHEDULE_COLUMNS = """
            id, tenant_id, employee_id, shift_id, schedule_date, source, template_id,
            department_id, status
            """;

    private static final String CLOCK_COLUMNS = """
            id, tenant_id, employee_id, work_date, clock_type, clock_time, source, status,
            late_minutes, early_minutes, ip, wifi_ssid, latitude, longitude, location,
            location_source, device, idempotency_key, remark, created_at
            """;

    private static final String LEAVE_TYPE_COLUMNS = """
            id, tenant_id, code, name, paid, annual_quota, unit, requires_balance, status
            """;

    private static final String LEAVE_COLUMNS = """
            id, tenant_id, employee_id, leave_type_id, start_date, end_date, days, reason, status,
            approver_employee_id, approver_iam_user_id, approver_name, approver_source,
            approved_at, comment, created_at, updated_at
            """;

    private static final String OVERTIME_COLUMNS = """
            id, tenant_id, employee_id, overtime_date, start_time, end_time, hours, overtime_type,
            reason, status, comp_time_days, approver_employee_id, approver_iam_user_id,
            approver_name, approver_source, approved_at, comment, created_at, updated_at
            """;

    private static final String EXCEPTION_COLUMNS = """
            id, tenant_id, employee_id, work_date, exception_type, detail, status, appeal_reason,
            appealed_at, resolved_by, resolved_at, resolution, created_at, updated_at
            """;

    private static final String SUMMARY_COLUMNS = """
            tenant_id, employee_id, summary_month, work_days, present_days, late_count, early_count,
            absent_days, leave_days, overtime_hours, status, closed_at, closed_by, created_at
            """;

    private final JdbcTemplate jdbc;

    public AttRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 班次

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<ShiftRow> findShifts(String tenantId) {
        return jdbc.query("SELECT " + SHIFT_COLUMNS + " FROM att_shift WHERE tenant_id = ?"
                        + " ORDER BY code", (rs, i) -> mapShift(rs), tenantId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<ShiftRow> findShift(String tenantId, String id) {
        return jdbc.query("SELECT " + SHIFT_COLUMNS
                                + " FROM att_shift WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapShift(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理编码，入参依次为租户标识、编码、excludeId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @param excludeId excludeId 入参
     *
     * @return 编码
     */
    public boolean shiftCodeExists(String tenantId, String code, String excludeId) {
        Integer count = excludeId == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM att_shift WHERE tenant_id = ? AND code = ?",
                        Integer.class, tenantId, code)
                : jdbc.queryForObject("""
                        SELECT COUNT(*) FROM att_shift
                        WHERE tenant_id = ? AND code = ? AND id <> ?
                        """, Integer.class, tenantId, code, excludeId);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertShift(ShiftRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_shift (id, tenant_id, code, name, start_time, end_time,
                            break_minutes, flex_minutes, late_grace_minutes, early_grace_minutes,
                            status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.code(), row.name(), Time.valueOf(row.startTime()),
                Time.valueOf(row.endTime()), row.breakMinutes(), row.flexMinutes(),
                row.lateGraceMinutes(), row.earlyGraceMinutes(), row.status(), now, now);
    }

    public int updateShift(String tenantId, String id, String name, LocalTime startTime,
                           LocalTime endTime, int breakMinutes, int flexMinutes,
                           int lateGraceMinutes, int earlyGraceMinutes, String status) {
        return jdbc.update("""
                UPDATE att_shift SET name = ?, start_time = ?, end_time = ?, break_minutes = ?,
                    flex_minutes = ?, late_grace_minutes = ?, early_grace_minutes = ?, status = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, Time.valueOf(startTime), Time.valueOf(endTime), breakMinutes, flexMinutes,
                lateGraceMinutes, earlyGraceMinutes, status, Timestamp.from(Instant.now()),
                tenantId, id);
    }

    // ---------------------------------------------------------------- 排班模板

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<TemplateRow> findTemplates(String tenantId) {
        return jdbc.query("SELECT " + TEMPLATE_COLUMNS
                        + " FROM att_schedule_template WHERE tenant_id = ? ORDER BY code",
                (rs, i) -> mapTemplate(rs), tenantId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<TemplateRow> findTemplate(String tenantId, String id) {
        return jdbc.query("SELECT " + TEMPLATE_COLUMNS
                                + " FROM att_schedule_template WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapTemplate(rs), tenantId, id).stream().findFirst();
    }

    // ---------------------------------------------------------------- 排班

    public List<ScheduleRow> findSchedules(String tenantId, String employeeId, LocalDate from,
                                           LocalDate to) {
        return jdbc.query("SELECT " + SCHEDULE_COLUMNS
                        + " FROM att_schedule WHERE tenant_id = ? AND employee_id = ?"
                        + " AND schedule_date BETWEEN ? AND ? ORDER BY schedule_date",
                (rs, i) -> mapSchedule(rs), tenantId, employeeId, sqlDate(from), sqlDate(to));
    }

    /**
     * 查询排班，入参依次为租户标识、员工标识、业务日期。
     *
     * @param tenantId 租户标识
     *
     * @param employeeId 员工标识
     *
     * @param date 业务日期
     *
     * @return 排班
     */
    public Optional<ScheduleRow> findSchedule(String tenantId, String employeeId, LocalDate date) {
        return jdbc.query("SELECT " + SCHEDULE_COLUMNS
                                + " FROM att_schedule WHERE tenant_id = ? AND employee_id = ?"
                                + " AND schedule_date = ?",
                        (rs, i) -> mapSchedule(rs), tenantId, employeeId, sqlDate(date))
                .stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、业务日期。
     *
     * @param tenantId 租户标识
     *
     * @param date 业务日期
     *
     * @return 相关数据
     */
    public List<ScheduleRow> findSchedulesByDate(String tenantId, LocalDate date) {
        return jdbc.query("SELECT " + SCHEDULE_COLUMNS
                        + " FROM att_schedule WHERE tenant_id = ? AND schedule_date = ?",
                (rs, i) -> mapSchedule(rs), tenantId, sqlDate(date));
    }

    /**
     * 查询相关数据，入参依次为租户标识、起始时间、截止时间。
     *
     * @param tenantId 租户标识
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<ScheduleRow> findSchedulesBetween(String tenantId, LocalDate from, LocalDate to) {
        return jdbc.query("SELECT " + SCHEDULE_COLUMNS
                        + " FROM att_schedule WHERE tenant_id = ? AND schedule_date BETWEEN ? AND ?"
                        + " ORDER BY employee_id, schedule_date",
                (rs, i) -> mapSchedule(rs), tenantId, sqlDate(from), sqlDate(to));
    }

    /**
     * 写入排班，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertSchedule(ScheduleRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_schedule (id, tenant_id, employee_id, shift_id, schedule_date,
                            source, template_id, department_id, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeId(), row.shiftId(), sqlDate(row.date()),
                row.source(), row.templateId(), row.departmentId(), row.status(), now, now);
    }

    public int updateSchedule(String tenantId, String employeeId, LocalDate date, String shiftId,
                              String source, String templateId, String departmentId) {
        return jdbc.update("""
                UPDATE att_schedule SET shift_id = ?, source = ?, template_id = ?, department_id = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND employee_id = ? AND schedule_date = ?
                """, shiftId, source, templateId, departmentId, Timestamp.from(Instant.now()),
                tenantId, employeeId, sqlDate(date));
    }

    // ---------------------------------------------------------------- 打卡

    /**
     * 查询幂等密钥，入参依次为租户标识、幂等键。
     *
     * @param tenantId 租户标识
     *
     * @param key 幂等键
     *
     * @return 幂等密钥
     */
    public Optional<ClockRow> findClockByIdempotencyKey(String tenantId, String key) {
        return jdbc.query("SELECT " + CLOCK_COLUMNS
                                + " FROM att_clock_record WHERE tenant_id = ? AND idempotency_key = ?",
                        (rs, i) -> mapClock(rs), tenantId, key).stream().findFirst();
    }

    public Optional<ClockRow> findClockBetween(String tenantId, String employeeId, LocalDate date,
                                               String clockType, LocalDateTime from,
                                               LocalDateTime to) {
        return jdbc.query("SELECT " + CLOCK_COLUMNS
                                + " FROM att_clock_record WHERE tenant_id = ? AND employee_id = ?"
                                + " AND work_date = ? AND clock_type = ? AND clock_time BETWEEN ? AND ?"
                                + " ORDER BY clock_time LIMIT 1",
                        (rs, i) -> mapClock(rs), tenantId, employeeId, sqlDate(date), clockType,
                        Timestamp.valueOf(from), Timestamp.valueOf(to)).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertClock(ClockRow row) {
        jdbc.update("""
                        INSERT INTO att_clock_record (id, tenant_id, employee_id, work_date, clock_type,
                            clock_time, source, status, late_minutes, early_minutes, ip, wifi_ssid,
                            latitude, longitude, location, location_source, device,
                            idempotency_key, remark, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeId(), sqlDate(row.workDate()),
                row.clockType(), Timestamp.valueOf(row.clockTime()), row.source(), row.status(),
                row.lateMinutes(), row.earlyMinutes(), row.ip(), row.wifiSsid(), row.latitude(),
                row.longitude(), row.location(), row.locationSource(), row.device(),
                row.idempotencyKey(), row.remark(), Timestamp.from(row.createdAt()));
    }

    public List<ClockRow> findClocks(String tenantId, String employeeId, LocalDate from,
                                     LocalDate to) {
        return jdbc.query("SELECT " + CLOCK_COLUMNS
                        + " FROM att_clock_record WHERE tenant_id = ? AND employee_id = ?"
                        + " AND work_date BETWEEN ? AND ? ORDER BY work_date, clock_time",
                (rs, i) -> mapClock(rs), tenantId, employeeId, sqlDate(from), sqlDate(to));
    }

    /**
     * 查询相关数据，入参依次为租户标识、业务日期。
     *
     * @param tenantId 租户标识
     *
     * @param date 业务日期
     *
     * @return 相关数据
     */
    public List<ClockRow> findClocksByDate(String tenantId, LocalDate date) {
        return jdbc.query("SELECT " + CLOCK_COLUMNS
                        + " FROM att_clock_record WHERE tenant_id = ? AND work_date = ?"
                        + " ORDER BY clock_time",
                (rs, i) -> mapClock(rs), tenantId, sqlDate(date));
    }

    /**
     * 查询相关数据，入参依次为租户标识、起始时间、截止时间。
     *
     * @param tenantId 租户标识
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<ClockRow> findClocksBetween(String tenantId, LocalDate from, LocalDate to) {
        return jdbc.query("SELECT " + CLOCK_COLUMNS
                        + " FROM att_clock_record WHERE tenant_id = ? AND work_date BETWEEN ? AND ?"
                        + " ORDER BY employee_id, work_date, clock_time",
                (rs, i) -> mapClock(rs), tenantId, sqlDate(from), sqlDate(to));
    }

    // ---------------------------------------------------------------- 假期类型与额度

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<LeaveTypeRow> findLeaveTypes(String tenantId) {
        return jdbc.query("SELECT " + LEAVE_TYPE_COLUMNS
                        + " FROM att_leave_type WHERE tenant_id = ? ORDER BY code",
                (rs, i) -> mapLeaveType(rs), tenantId);
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<LeaveTypeRow> findLeaveType(String tenantId, String id) {
        return jdbc.query("SELECT " + LEAVE_TYPE_COLUMNS
                                + " FROM att_leave_type WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapLeaveType(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public Optional<LeaveTypeRow> findLeaveTypeByCode(String tenantId, String code) {
        return jdbc.query("SELECT " + LEAVE_TYPE_COLUMNS
                                + " FROM att_leave_type WHERE tenant_id = ? AND code = ?",
                        (rs, i) -> mapLeaveType(rs), tenantId, code).stream().findFirst();
    }

    public Optional<LeaveBalanceRow> findLeaveBalance(String tenantId, String employeeId,
                                                      String leaveTypeId, int year) {
        return jdbc.query("""
                        SELECT tenant_id, employee_id, leave_type_id, leave_year, granted_days, used_days
                        FROM att_leave_balance
                        WHERE tenant_id = ? AND employee_id = ? AND leave_type_id = ? AND leave_year = ?
                        """,
                (rs, i) -> new LeaveBalanceRow(rs.getString("tenant_id"),
                        rs.getString("employee_id"), rs.getString("leave_type_id"),
                        rs.getInt("leave_year"), rs.getBigDecimal("granted_days"),
                        rs.getBigDecimal("used_days")),
                tenantId, employeeId, leaveTypeId, year).stream().findFirst();
    }

    public void insertLeaveBalance(String tenantId, String employeeId, String leaveTypeId, int year,
                                   BigDecimal grantedDays) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_leave_balance (tenant_id, employee_id, leave_type_id,
                            leave_year, granted_days, used_days, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """, tenantId, employeeId, leaveTypeId, year, grantedDays,
                BigDecimal.ZERO, now, now);
    }

    public int updateLeaveBalanceUsed(String tenantId, String employeeId, String leaveTypeId,
                                      int year, BigDecimal usedDays) {
        return jdbc.update("""
                UPDATE att_leave_balance SET used_days = ?, updated_at = ?
                WHERE tenant_id = ? AND employee_id = ? AND leave_type_id = ? AND leave_year = ?
                """, usedDays, Timestamp.from(Instant.now()), tenantId, employeeId, leaveTypeId, year);
    }

    public int addLeaveBalanceGranted(String tenantId, String employeeId, String leaveTypeId,
                                      int year, BigDecimal delta) {
        return jdbc.update("""
                UPDATE att_leave_balance SET granted_days = granted_days + ?, updated_at = ?
                WHERE tenant_id = ? AND employee_id = ? AND leave_type_id = ? AND leave_year = ?
                """, delta, Timestamp.from(Instant.now()), tenantId, employeeId, leaveTypeId, year);
    }

    // ---------------------------------------------------------------- 请假

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertLeave(LeaveRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_leave_request (id, tenant_id, employee_id, leave_type_id,
                            start_date, end_date, days, reason, status, approver_employee_id,
                            approver_iam_user_id, approver_name, approver_source, approved_at,
                            comment, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeId(), row.leaveTypeId(),
                sqlDate(row.startDate()), sqlDate(row.endDate()), row.days(), row.reason(),
                row.status(), row.approverEmployeeId(), row.approverIamUserId(),
                row.approverName(), row.approverSource(),
                row.approvedAt() == null ? null : Timestamp.from(row.approvedAt()),
                row.comment(), now, now);
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<LeaveRow> findLeave(String tenantId, String id) {
        return jdbc.query("SELECT " + LEAVE_COLUMNS
                                + " FROM att_leave_request WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapLeave(rs), tenantId, id).stream().findFirst();
    }

    public int updateLeaveStatus(String tenantId, String id, String status, Instant approvedAt,
                                 String comment) {
        return jdbc.update("""
                UPDATE att_leave_request SET status = ?, approved_at = ?, comment = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, status, approvedAt == null ? null : Timestamp.from(approvedAt), comment,
                Timestamp.from(Instant.now()), tenantId, id);
    }

    public List<LeaveRow> findLeaves(String tenantId, String employeeId, String status,
                                     LocalDate from, LocalDate to) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + LEAVE_COLUMNS
                + " FROM att_leave_request WHERE tenant_id = ?");
        params.add(tenantId);
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND employee_id = ?");
            params.add(employeeId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            sql.append(" AND status = ?");
            params.add(status);
        }
        if (from != null) {
            sql.append(" AND end_date >= ?");
            params.add(sqlDate(from));
        }
        if (to != null) {
            sql.append(" AND start_date <= ?");
            params.add(sqlDate(to));
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT 500");
        return jdbc.query(sql.toString(), (rs, i) -> mapLeave(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、业务日期。
     *
     * @param tenantId 租户标识
     *
     * @param date 业务日期
     *
     * @return 相关数据
     */
    public List<LeaveRow> findApprovedLeavesOn(String tenantId, LocalDate date) {
        return jdbc.query("SELECT " + LEAVE_COLUMNS
                        + " FROM att_leave_request WHERE tenant_id = ? AND status = 'APPROVED'"
                        + " AND start_date <= ? AND end_date >= ?",
                (rs, i) -> mapLeave(rs), tenantId, sqlDate(date), sqlDate(date));
    }

    // ---------------------------------------------------------------- 加班

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertOvertime(OvertimeRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_overtime_request (id, tenant_id, employee_id, overtime_date,
                            start_time, end_time, hours, overtime_type, reason, status,
                            comp_time_days, approver_employee_id, approver_iam_user_id,
                            approver_name, approver_source, approved_at, comment, created_at,
                            updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeId(), sqlDate(row.overtimeDate()),
                Time.valueOf(row.startTime()), Time.valueOf(row.endTime()), row.hours(),
                row.type(), row.reason(), row.status(), row.compTimeDays(),
                row.approverEmployeeId(), row.approverIamUserId(), row.approverName(),
                row.approverSource(),
                row.approvedAt() == null ? null : Timestamp.from(row.approvedAt()),
                row.comment(), now, now);
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<OvertimeRow> findOvertime(String tenantId, String id) {
        return jdbc.query("SELECT " + OVERTIME_COLUMNS
                                + " FROM att_overtime_request WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapOvertime(rs), tenantId, id).stream().findFirst();
    }

    public int updateOvertimeStatus(String tenantId, String id, String status, Instant approvedAt,
                                    String comment) {
        return jdbc.update("""
                UPDATE att_overtime_request SET status = ?, approved_at = ?, comment = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, status, approvedAt == null ? null : Timestamp.from(approvedAt), comment,
                Timestamp.from(Instant.now()), tenantId, id);
    }

    public List<OvertimeRow> findOvertimes(String tenantId, String employeeId, String status,
                                           LocalDate from, LocalDate to) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + OVERTIME_COLUMNS
                + " FROM att_overtime_request WHERE tenant_id = ?");
        params.add(tenantId);
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND employee_id = ?");
            params.add(employeeId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            sql.append(" AND status = ?");
            params.add(status);
        }
        if (from != null) {
            sql.append(" AND overtime_date >= ?");
            params.add(sqlDate(from));
        }
        if (to != null) {
            sql.append(" AND overtime_date <= ?");
            params.add(sqlDate(to));
        }
        sql.append(" ORDER BY overtime_date DESC, created_at DESC LIMIT 500");
        return jdbc.query(sql.toString(), (rs, i) -> mapOvertime(rs), params.toArray());
    }

    // ---------------------------------------------------------------- 考勤异常

    /**
     * 查询异常，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 异常
     */
    public Optional<ExceptionRow> findException(String tenantId, String id) {
        return jdbc.query("SELECT " + EXCEPTION_COLUMNS
                                + " FROM att_exception WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapException(rs), tenantId, id).stream().findFirst();
    }

    public Optional<ExceptionRow> findExceptionByKey(String tenantId, String employeeId,
                                                     LocalDate workDate, String type) {
        return jdbc.query("SELECT " + EXCEPTION_COLUMNS
                                + " FROM att_exception WHERE tenant_id = ? AND employee_id = ?"
                                + " AND work_date = ? AND exception_type = ?",
                        (rs, i) -> mapException(rs), tenantId, employeeId, sqlDate(workDate), type)
                .stream().findFirst();
    }

    /**
     * 写入异常，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertException(ExceptionRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_exception (id, tenant_id, employee_id, work_date,
                            exception_type, detail, status, appeal_reason, appealed_at, resolved_by,
                            resolved_at, resolution, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """,
                row.id(), row.tenantId(), row.employeeId(), sqlDate(row.workDate()), row.type(),
                row.detail(), row.status(), row.appealReason(),
                row.appealedAt() == null ? null : Timestamp.from(row.appealedAt()),
                row.resolvedBy(),
                row.resolvedAt() == null ? null : Timestamp.from(row.resolvedAt()),
                row.resolution(), now, now);
    }

    /**
     * 更新异常，入参依次为租户标识、主键、变更原因、appealedAt 入参。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param reason 变更原因
     *
     * @param appealedAt appealedAt 入参
     *
     * @return 异常
     */
    public int updateExceptionAppeal(String tenantId, String id, String reason, Instant appealedAt) {
        return jdbc.update("""
                UPDATE att_exception SET status = 'APPEALED', appeal_reason = ?, appealed_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('OPEN', 'REJECTED')
                """, reason, Timestamp.from(appealedAt), Timestamp.from(Instant.now()), tenantId, id);
    }

    public int updateExceptionResolve(String tenantId, String id, String status, String resolvedBy,
                                      Instant resolvedAt, String resolution) {
        return jdbc.update("""
                UPDATE att_exception SET status = ?, resolved_by = ?, resolved_at = ?,
                    resolution = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('OPEN', 'APPEALED')
                """, status, resolvedBy, Timestamp.from(resolvedAt), resolution,
                Timestamp.from(Instant.now()), tenantId, id);
    }

    public List<ExceptionRow> findExceptions(String tenantId, String employeeId, String status,
                                             LocalDate from, LocalDate to) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + EXCEPTION_COLUMNS
                + " FROM att_exception WHERE tenant_id = ?");
        params.add(tenantId);
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND employee_id = ?");
            params.add(employeeId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            sql.append(" AND status = ?");
            params.add(status);
        }
        if (from != null) {
            sql.append(" AND work_date >= ?");
            params.add(sqlDate(from));
        }
        if (to != null) {
            sql.append(" AND work_date <= ?");
            params.add(sqlDate(to));
        }
        sql.append(" ORDER BY work_date DESC, exception_type LIMIT 500");
        return jdbc.query(sql.toString(), (rs, i) -> mapException(rs), params.toArray());
    }

    // ---------------------------------------------------------------- 月度汇总与月结

    /**
     * 查询相关数据，入参依次为租户标识、业务期间。
     *
     * @param tenantId 租户标识
     *
     * @param month 业务期间
     *
     * @return 相关数据
     */
    public Optional<MonthCloseRow> findMonthClose(String tenantId, String month) {
        return jdbc.query("""
                        SELECT tenant_id, summary_month, status, employee_count, closed_at, closed_by
                        FROM att_month_close WHERE tenant_id = ? AND summary_month = ?
                        """,
                (rs, i) -> new MonthCloseRow(rs.getString("tenant_id"), rs.getString("summary_month"),
                        rs.getString("status"), rs.getInt("employee_count"),
                        instant(rs, "closed_at"), rs.getString("closed_by")),
                tenantId, month).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertMonthClose(MonthCloseRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_month_close (tenant_id, summary_month, status, employee_count,
                            closed_at, closed_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """, row.tenantId(), row.month(), row.status(), row.employeeCount(),
                Timestamp.from(row.closedAt()), row.closedBy(), now, now);
    }

    /**
     * 查询相关数据，入参依次为租户标识、员工标识、业务期间。
     *
     * @param tenantId 租户标识
     *
     * @param employeeId 员工标识
     *
     * @param month 业务期间
     *
     * @return 相关数据
     */
    public Optional<SummaryRow> findMonthSummary(String tenantId, String employeeId, String month) {
        return jdbc.query("SELECT " + SUMMARY_COLUMNS
                                + " FROM att_month_summary WHERE tenant_id = ? AND employee_id = ?"
                                + " AND summary_month = ?",
                        (rs, i) -> mapSummary(rs), tenantId, employeeId, month).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、业务期间。
     *
     * @param tenantId 租户标识
     *
     * @param month 业务期间
     *
     * @return 相关数据
     */
    public List<SummaryRow> findMonthSummaries(String tenantId, String month) {
        return jdbc.query("SELECT " + SUMMARY_COLUMNS
                        + " FROM att_month_summary WHERE tenant_id = ? AND summary_month = ?"
                        + " ORDER BY employee_id", (rs, i) -> mapSummary(rs), tenantId, month);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertMonthSummary(SummaryRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO att_month_summary (tenant_id, employee_id, summary_month, work_days,
                            present_days, late_count, early_count, absent_days, leave_days,
                            overtime_hours, status, closed_at, closed_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.tenantId(), row.employeeId(), row.month(), row.workDays(), row.presentDays(),
                row.lateCount(), row.earlyCount(), row.absentDays(), row.leaveDays(),
                row.overtimeHours(), row.status(),
                row.closedAt() == null ? null : Timestamp.from(row.closedAt()),
                row.closedBy(), now, now);
    }

    /**
     * 更新相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     *
     * @return 相关数据
     */
    public int updateMonthSummary(SummaryRow row) {
        return jdbc.update("""
                UPDATE att_month_summary SET work_days = ?, present_days = ?, late_count = ?,
                    early_count = ?, absent_days = ?, leave_days = ?, overtime_hours = ?,
                    status = ?, closed_at = ?, closed_by = ?, updated_at = ?
                WHERE tenant_id = ? AND employee_id = ? AND summary_month = ?
                """, row.workDays(), row.presentDays(), row.lateCount(), row.earlyCount(),
                row.absentDays(), row.leaveDays(), row.overtimeHours(), row.status(),
                row.closedAt() == null ? null : Timestamp.from(row.closedAt()),
                row.closedBy(), Timestamp.from(Instant.now()), row.tenantId(), row.employeeId(),
                row.month());
    }

    // ---------------------------------------------------------------- 映射

    private ShiftRow mapShift(ResultSet rs) throws SQLException {
        return new ShiftRow(rs.getString("id"), rs.getString("tenant_id"), rs.getString("code"),
                rs.getString("name"), localTime(rs, "start_time"), localTime(rs, "end_time"),
                rs.getInt("break_minutes"), rs.getInt("flex_minutes"),
                rs.getInt("late_grace_minutes"), rs.getInt("early_grace_minutes"),
                rs.getString("status"));
    }

    private TemplateRow mapTemplate(ResultSet rs) throws SQLException {
        return new TemplateRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("code"), rs.getString("name"), rs.getString("shift_id"),
                rs.getString("workdays"), rs.getString("status"));
    }

    private ScheduleRow mapSchedule(ResultSet rs) throws SQLException {
        return new ScheduleRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("employee_id"), rs.getString("shift_id"),
                localDate(rs, "schedule_date"), rs.getString("source"),
                rs.getString("template_id"), rs.getString("department_id"),
                rs.getString("status"));
    }

    private ClockRow mapClock(ResultSet rs) throws SQLException {
        return new ClockRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("employee_id"), localDate(rs, "work_date"),
                rs.getString("clock_type"), localDateTime(rs, "clock_time"), rs.getString("source"),
                rs.getString("status"), rs.getInt("late_minutes"), rs.getInt("early_minutes"),
                rs.getString("ip"), rs.getString("wifi_ssid"), rs.getBigDecimal("latitude"),
                rs.getBigDecimal("longitude"), rs.getString("location"),
                rs.getString("location_source"), rs.getString("device"),
                rs.getString("idempotency_key"), rs.getString("remark"),
                instant(rs, "created_at"));
    }

    private LeaveTypeRow mapLeaveType(ResultSet rs) throws SQLException {
        return new LeaveTypeRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("code"), rs.getString("name"), rs.getBoolean("paid"),
                rs.getBigDecimal("annual_quota"), rs.getString("unit"),
                rs.getBoolean("requires_balance"), rs.getString("status"));
    }

    private LeaveRow mapLeave(ResultSet rs) throws SQLException {
        return new LeaveRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("employee_id"), rs.getString("leave_type_id"),
                localDate(rs, "start_date"), localDate(rs, "end_date"), rs.getBigDecimal("days"),
                rs.getString("reason"), rs.getString("status"),
                rs.getString("approver_employee_id"), rs.getString("approver_iam_user_id"),
                rs.getString("approver_name"), rs.getString("approver_source"),
                instant(rs, "approved_at"), rs.getString("comment"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private OvertimeRow mapOvertime(ResultSet rs) throws SQLException {
        return new OvertimeRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("employee_id"), localDate(rs, "overtime_date"),
                localTime(rs, "start_time"), localTime(rs, "end_time"),
                rs.getBigDecimal("hours"), rs.getString("overtime_type"), rs.getString("reason"),
                rs.getString("status"), rs.getBigDecimal("comp_time_days"),
                rs.getString("approver_employee_id"), rs.getString("approver_iam_user_id"),
                rs.getString("approver_name"), rs.getString("approver_source"),
                instant(rs, "approved_at"), rs.getString("comment"),
                instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private ExceptionRow mapException(ResultSet rs) throws SQLException {
        return new ExceptionRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("employee_id"), localDate(rs, "work_date"),
                rs.getString("exception_type"), rs.getString("detail"), rs.getString("status"),
                rs.getString("appeal_reason"), instant(rs, "appealed_at"),
                rs.getString("resolved_by"), instant(rs, "resolved_at"),
                rs.getString("resolution"), instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private SummaryRow mapSummary(ResultSet rs) throws SQLException {
        return new SummaryRow(rs.getString("tenant_id"), rs.getString("employee_id"),
                rs.getString("summary_month"), rs.getInt("work_days"), rs.getInt("present_days"),
                rs.getInt("late_count"), rs.getInt("early_count"),
                rs.getBigDecimal("absent_days"), rs.getBigDecimal("leave_days"),
                rs.getBigDecimal("overtime_hours"), rs.getString("status"),
                instant(rs, "closed_at"), rs.getString("closed_by"));
    }

    private static Date sqlDate(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static LocalTime localTime(ResultSet rs, String column) throws SQLException {
        Time value = rs.getTime(column);
        return value == null ? null : value.toLocalTime();
    }

    private static LocalDateTime localDateTime(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    // ---------------------------------------------------------------- 行记录

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ShiftRow(String id, String tenantId, String code, String name,
                           LocalTime startTime, LocalTime endTime, int breakMinutes,
                           int flexMinutes, int lateGraceMinutes, int earlyGraceMinutes,
                           String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record TemplateRow(String id, String tenantId, String code, String name, String shiftId,
                              String workdays, String status) {
    }

    /**
     * 排班记录，作为人力资源域内部传递的数据载体。
     */
    public record ScheduleRow(String id, String tenantId, String employeeId, String shiftId,
                              LocalDate date, String source, String templateId,
                              String departmentId, String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ClockRow(String id, String tenantId, String employeeId, LocalDate workDate,
                           String clockType, LocalDateTime clockTime, String source, String status,
                           int lateMinutes, int earlyMinutes, String ip, String wifiSsid,
                           BigDecimal latitude, BigDecimal longitude, String location,
                           String locationSource, String device, String idempotencyKey,
                           String remark, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record LeaveTypeRow(String id, String tenantId, String code, String name, boolean paid,
                               BigDecimal annualQuota, String unit, boolean requiresBalance,
                               String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record LeaveBalanceRow(String tenantId, String employeeId, String leaveTypeId, int year,
                                  BigDecimal grantedDays, BigDecimal usedDays) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record LeaveRow(String id, String tenantId, String employeeId, String leaveTypeId,
                           LocalDate startDate, LocalDate endDate, BigDecimal days, String reason,
                           String status, String approverEmployeeId, String approverIamUserId,
                           String approverName, String approverSource, Instant approvedAt,
                           String comment, Instant createdAt, Instant updatedAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record OvertimeRow(String id, String tenantId, String employeeId,
                              LocalDate overtimeDate, LocalTime startTime, LocalTime endTime,
                              BigDecimal hours, String type, String reason, String status,
                              BigDecimal compTimeDays, String approverEmployeeId,
                              String approverIamUserId, String approverName, String approverSource,
                              Instant approvedAt, String comment, Instant createdAt,
                              Instant updatedAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ExceptionRow(String id, String tenantId, String employeeId, LocalDate workDate,
                               String type, String detail, String status, String appealReason,
                               Instant appealedAt, String resolvedBy, Instant resolvedAt,
                               String resolution, Instant createdAt, Instant updatedAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record SummaryRow(String tenantId, String employeeId, String month, int workDays,
                             int presentDays, int lateCount, int earlyCount,
                             BigDecimal absentDays, BigDecimal leaveDays,
                             BigDecimal overtimeHours, String status, Instant closedAt,
                             String closedBy) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record MonthCloseRow(String tenantId, String month, String status, int employeeCount,
                                Instant closedAt, String closedBy) {
    }
}
