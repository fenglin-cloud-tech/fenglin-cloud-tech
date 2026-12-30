package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.hcm.dao.AttRepository;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dto.AttDtos.AppealRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.Calendar;
import com.fenglin.cloud.hcm.dto.AttDtos.CalendarDay;
import com.fenglin.cloud.hcm.dto.AttDtos.ClockRecord;
import com.fenglin.cloud.hcm.dto.AttDtos.ClockRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.ClockResult;
import com.fenglin.cloud.hcm.dto.AttDtos.ExceptionView;
import com.fenglin.cloud.hcm.dto.AttDtos.RecordPage;
import com.fenglin.cloud.hcm.dto.AttDtos.ResolveRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.Team;
import com.fenglin.cloud.hcm.dto.AttDtos.TeamRow;
import com.fenglin.cloud.hcm.dto.AttDtos.Today;
import com.fenglin.cloud.hcm.dto.AttDtos.TodayEmployee;
import com.fenglin.cloud.hcm.dto.AttDtos.TodayLeave;
import com.fenglin.cloud.hcm.dto.AttDtos.TodayShift;
import com.fenglin.cloud.hcm.event.AttTopics;

/**
 * 考勤打卡与异常：Web/移动打卡（时间、GPS/WiFi/IP、来源）、迟到/早退/缺卡判定、
 * 重复打卡幂等、考勤日历、团队看板与异常申诉/处理。
 */
@Service
public class AttAttendanceService {

    private static final Set<String> CLOCK_TYPES = Set.of("IN", "OUT");
    private static final Set<String> CLOCK_SOURCES = Set.of("WEB", "MOBILE");
    private static final Set<String> LOCATION_SOURCES = Set.of("GPS", "MANUAL");
    private static final Set<String> EXCEPTION_STATUSES =
            Set.of("ALL", "OPEN", "APPEALED", "RESOLVED", "REJECTED");

    private final AttRepository repository;
    private final HcmRepository hcmRepository;
    private final HcmScopeResolver scopeResolver;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public AttAttendanceService(AttRepository repository, HcmRepository hcmRepository,
                                HcmScopeResolver scopeResolver, DomainEventPublisher eventPublisher,
                                AuditClient auditClient) {
        this.repository = repository;
        this.hcmRepository = hcmRepository;
        this.scopeResolver = scopeResolver;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 今日与打卡

    /**
     * 处理相关数据，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public Today today(String employeeId) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        HcmRepository.EmployeeRow employee = AttSupport.targetEmployee(hcmRepository, scope,
                tenantId, employeeId);
        LocalDate date = LocalDate.now();
        AttRepository.ScheduleRow schedule = repository.findSchedule(tenantId, employee.id(), date)
                .orElse(null);
        AttRepository.ShiftRow shift = schedule == null ? null
                : repository.findShift(tenantId, schedule.shiftId()).orElse(null);
        List<AttRepository.ClockRow> clocks = repository.findClocks(tenantId, employee.id(), date,
                date);
        ensureExceptions(tenantId, employee, date, date);
        int openExceptions = (int) repository.findExceptions(tenantId, employee.id(), null, date, date)
                .stream().filter(row -> "OPEN".equals(row.status()) || "APPEALED".equals(row.status()))
                .count();
        AttRepository.LeaveRow leave = approvedLeaveOn(tenantId, employee.id(), date);
        String status = dailyStatus(shift, clocks, leave, date, LocalDate.now());
        int lateMinutes = max(clocks, "IN", "late");
        int earlyMinutes = max(clocks, "OUT", "early");
        return new Today(date.toString(), new TodayEmployee(employee.id(), employee.employeeNo(),
                employee.name(), departmentName(tenantId, employee.departmentId())),
                shift == null ? null : new TodayShift(shift.id(), shift.name(),
                        AttSupport.time(shift.startTime()), AttSupport.time(shift.endTime()),
                        shift.breakMinutes()),
                schedule == null ? null : schedule.source(), clocks.stream()
                        .map(row -> toClockRecord(row, employee.name())).toList(), status,
                lateMinutes, earlyMinutes, openExceptions,
                leave == null ? null : new TodayLeave(leaveTypeName(tenantId, leave.leaveTypeId()),
                        leave.startDate().toString(), leave.endDate().toString(), leave.days()));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ClockResult clock(ClockRequest request) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        HcmRepository.EmployeeRow employee = AttSupport.targetEmployee(hcmRepository, scope,
                tenantId, request.employeeId());
        String clockType = AttSupport.requireText(request.clockType(), "打卡类型").toUpperCase();
        if (!CLOCK_TYPES.contains(clockType)) {
            throw ApiException.badRequest("打卡类型仅支持 IN 或 OUT");
        }
        String source = AttSupport.textOrNull(request.source()) == null ? "WEB"
                : request.source().trim().toUpperCase();
        if (!CLOCK_SOURCES.contains(source)) {
            throw ApiException.badRequest("打卡来源仅支持 WEB 或 MOBILE");
        }
        String locationSource = AttSupport.textOrNull(request.locationSource());
        if (locationSource != null) {
            locationSource = locationSource.toUpperCase();
            if (!LOCATION_SOURCES.contains(locationSource)) {
                throw ApiException.badRequest("定位来源仅支持 GPS 或 MANUAL");
            }
        }
        LocalDateTime clockTime = AttSupport.parseDateTime(request.clockTime(), "clockTime",
                LocalDateTime.now().withNano(0));
        LocalDate workDate = clockTime.toLocalDate();
        ensureMonthOpen(tenantId, workDate);

        String idempotencyKey = AttSupport.textOrNull(request.idempotencyKey());
        if (idempotencyKey != null) {
            AttRepository.ClockRow existing = repository
                    .findClockByIdempotencyKey(tenantId, idempotencyKey).orElse(null);
            if (existing != null) {
                if (!existing.employeeId().equals(employee.id())) {
                    throw AttSupport.conflict("幂等键已被其他员工打卡占用");
                }
                return new ClockResult(toClockRecord(existing, employee.name()), true,
                        "重复打卡已幂等返回首次记录");
            }
        } else {
            AttRepository.ClockRow recent = repository.findClockBetween(tenantId, employee.id(),
                    workDate, clockType, clockTime.minusSeconds(120), clockTime.plusSeconds(120))
                    .orElse(null);
            if (recent != null) {
                return new ClockResult(toClockRecord(recent, employee.name()), true,
                        "检测到两分钟内的重复打卡，已幂等返回首次记录");
            }
        }

        AttRepository.ScheduleRow schedule = repository.findSchedule(tenantId, employee.id(),
                workDate).orElse(null);
        AttRepository.ShiftRow shift = schedule == null ? null
                : repository.findShift(tenantId, schedule.shiftId()).orElse(null);
        List<AttRepository.ClockRow> dayClocks = repository.findClocks(tenantId, employee.id(),
                workDate, workDate);
        LocalDateTime clockIn = "IN".equals(clockType) ? clockTime : null;
        LocalDateTime clockOut = "OUT".equals(clockType) ? clockTime : null;
        for (AttRepository.ClockRow row : dayClocks) {
            if ("IN".equals(row.clockType()) && clockIn == null) {
                clockIn = row.clockTime();
            }
            if ("OUT".equals(row.clockType()) && clockOut == null) {
                clockOut = row.clockTime();
            }
        }
        AttClockRules.DayEvaluation evaluation = shift == null
                ? new AttClockRules.DayEvaluation(0, 0, AttClockRules.NORMAL, AttClockRules.NORMAL)
                : AttClockRules.evaluate(shift.startTime(), shift.endTime(), shift.flexMinutes(),
                shift.lateGraceMinutes(), shift.earlyGraceMinutes(), workDate, clockIn, clockOut);
        String status = "IN".equals(clockType) ? evaluation.inStatus() : evaluation.outStatus();
        int lateMinutes = "IN".equals(clockType) ? evaluation.lateMinutes() : 0;
        int earlyMinutes = "OUT".equals(clockType) ? evaluation.earlyMinutes() : 0;

        AttRepository.ClockRow row = new AttRepository.ClockRow(HcmSupport.newId("clk_"), tenantId,
                employee.id(), workDate, clockType, clockTime, source, status, lateMinutes,
                earlyMinutes, AttSupport.textOrNull(request.ip()),
                AttSupport.textOrNull(request.wifiSsid()), request.latitude(), request.longitude(),
                AttSupport.textOrNull(request.location()), locationSource,
                AttSupport.textOrNull(request.device()), idempotencyKey,
                AttSupport.textOrNull(request.remark()), Instant.now());
        try {
            repository.insertClock(row);
        } catch (DuplicateKeyException ex) {
            AttRepository.ClockRow existing = idempotencyKey == null ? null
                    : repository.findClockByIdempotencyKey(tenantId, idempotencyKey).orElse(null);
            if (existing == null) {
                throw AttSupport.conflict("打卡记录唯一键冲突，请重试");
            }
            return new ClockResult(toClockRecord(existing, employee.name()), true,
                    "重复打卡已幂等返回首次记录");
        }
        if (AttClockRules.LATE.equals(status)) {
            ensureException(tenantId, employee, workDate, "LATE", "迟到 " + lateMinutes + " 分钟");
        } else if (AttClockRules.EARLY_LEAVE.equals(status)) {
            ensureException(tenantId, employee, workDate, "EARLY_LEAVE", "早退 " + earlyMinutes + " 分钟");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("clockRecordId", row.id());
        payload.put("employeeId", employee.id());
        payload.put("employeeNo", employee.employeeNo());
        payload.put("name", employee.name());
        payload.put("tenantId", tenantId);
        payload.put("workDate", workDate.toString());
        payload.put("clockType", clockType);
        payload.put("clockTime", AttSupport.iso(clockTime));
        payload.put("source", source);
        payload.put("status", status);
        payload.put("lateMinutes", lateMinutes);
        payload.put("earlyMinutes", earlyMinutes);
        payload.put("shiftId", shift == null ? null : shift.id());
        payload.put("idempotencyKey", idempotencyKey);
        payload.put("clockedAt", Instant.now().toString());
        eventPublisher.publish(AttTopics.CLOCKED, AttTopics.CLOCKED, payload);
        audit(tenantId, "ATT_CLOCK", row.id(), employee.name() + " " + clockType + " 打卡 "
                + clockTime + "，来源=" + source + "，判定=" + status);
        return new ClockResult(toClockRecord(row, employee.name()), false, "打卡成功");
    }

    // ---------------------------------------------------------------- 记录与日历

    /**
     * 处理相关数据，入参依次为员工标识、起始时间、截止时间。
     *
     * @param employeeId 员工标识
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public RecordPage records(String employeeId, String from, String to) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        LocalDate fromDate = AttSupport.parseDate(from, "from", LocalDate.now().minusDays(30));
        LocalDate toDate = AttSupport.parseDate(to, "to", LocalDate.now());
        if (toDate.isBefore(fromDate)) {
            throw ApiException.badRequest("to 不能早于 from");
        }
        List<HcmRepository.EmployeeRow> employees = resolveEmployees(tenantId, scope, employeeId);
        List<ClockRecord> items = new ArrayList<>();
        for (HcmRepository.EmployeeRow employee : employees) {
            for (AttRepository.ClockRow row : repository.findClocks(tenantId, employee.id(),
                    fromDate, toDate)) {
                items.add(toClockRecord(row, employee.name()));
            }
        }
        items.sort((a, b) -> b.clockTime().compareTo(a.clockTime()));
        return new RecordPage(items, items.size());
    }

    /**
     * 处理日历，入参依次为业务期间、员工标识。
     *
     * @param month 业务期间
     *
     * @param employeeId 员工标识
     *
     * @return 日历
     */
    public Calendar calendar(String month, String employeeId) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        YearMonth yearMonth = AttSupport.parseMonth(month, "month", YearMonth.now());
        HcmRepository.EmployeeRow employee = AttSupport.targetEmployee(hcmRepository, scope,
                tenantId, employeeId);
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();
        Map<String, AttRepository.ShiftRow> shifts = new LinkedHashMap<>();
        repository.findShifts(tenantId).forEach(shift -> shifts.put(shift.id(), shift));
        Map<LocalDate, AttRepository.ScheduleRow> schedules = new LinkedHashMap<>();
        repository.findSchedules(tenantId, employee.id(), start, end)
                .forEach(row -> schedules.put(row.date(), row));
        Map<LocalDate, List<AttRepository.ClockRow>> clocks = new LinkedHashMap<>();
        repository.findClocks(tenantId, employee.id(), start, end)
                .forEach(row -> clocks.computeIfAbsent(row.workDate(), key -> new ArrayList<>()).add(row));
        Map<LocalDate, AttRepository.LeaveRow> leaves = new LinkedHashMap<>();
        for (AttRepository.LeaveRow leave : repository.findLeaves(tenantId, employee.id(), "APPROVED",
                start, end)) {
            LocalDate cursor = leave.startDate().isBefore(start) ? start : leave.startDate();
            LocalDate last = leave.endDate().isAfter(end) ? end : leave.endDate();
            while (!cursor.isAfter(last)) {
                leaves.put(cursor, leave);
                cursor = cursor.plusDays(1);
            }
        }
        Map<LocalDate, BigDecimal> overtimeHours = new HashMap<>();
        for (AttRepository.OvertimeRow overtime : repository.findOvertimes(tenantId, employee.id(),
                "APPROVED", start, end)) {
            overtimeHours.merge(overtime.overtimeDate(), overtime.hours(), BigDecimal::add);
        }
        List<CalendarDay> items = new ArrayList<>();
        LocalDate today = LocalDate.now();
        LocalDate cursor = start;
        while (!cursor.isAfter(end)) {
            AttRepository.ScheduleRow schedule = schedules.get(cursor);
            List<AttRepository.ClockRow> dayClocks = clocks.getOrDefault(cursor, List.of());
            AttRepository.LeaveRow leave = leaves.get(cursor);
            BigDecimal overtime = overtimeHours.get(cursor);
            if (schedule == null && dayClocks.isEmpty() && leave == null && overtime == null) {
                cursor = cursor.plusDays(1);
                continue;
            }
            AttRepository.ShiftRow shift = schedule == null ? null : shifts.get(schedule.shiftId());
            String inTime = null;
            String outTime = null;
            int lateMinutes = 0;
            int earlyMinutes = 0;
            for (AttRepository.ClockRow row : dayClocks) {
                if ("IN".equals(row.clockType())) {
                    inTime = AttSupport.time(row.clockTime().toLocalTime());
                    lateMinutes = Math.max(lateMinutes, row.lateMinutes());
                } else {
                    outTime = AttSupport.time(row.clockTime().toLocalTime());
                    earlyMinutes = Math.max(earlyMinutes, row.earlyMinutes());
                }
            }
            String status;
            if (leave != null) {
                status = "LEAVE";
            } else if (shift == null) {
                status = "REST";
            } else if (dayClocks.isEmpty()) {
                status = cursor.isBefore(today) ? "ABSENT" : "NOT_CLOCKED";
            } else if (lateMinutes > 0) {
                status = "LATE";
            } else if (earlyMinutes > 0) {
                status = "EARLY_LEAVE";
            } else {
                status = "NORMAL";
            }
            items.add(new CalendarDay(cursor.toString(), shift == null ? null : shift.id(),
                    shift == null ? null : shift.name(),
                    shift == null ? null : AttSupport.time(shift.startTime()),
                    shift == null ? null : AttSupport.time(shift.endTime()), status, inTime, outTime,
                    lateMinutes, earlyMinutes, shift == null ? 0 : shift.breakMinutes(),
                    leave == null ? null : leaveTypeName(tenantId, leave.leaveTypeId()), overtime));
            cursor = cursor.plusDays(1);
        }
        return new Calendar(yearMonth.toString(), employee.id(), items);
    }

    // ---------------------------------------------------------------- 异常申诉

    /**
     * 处理相关数据，入参依次为状态、员工标识、起始时间、截止时间。
     *
     * @param status 状态
     *
     * @param employeeId 员工标识
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<ExceptionView> exceptions(String status, String employeeId, String from, String to) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        String resolvedStatus = resolveExceptionStatus(status);
        LocalDate fromDate = AttSupport.parseDate(from, "from",
                LocalDate.now().withDayOfMonth(1));
        LocalDate toDate = AttSupport.parseDate(to, "to", LocalDate.now());
        if (toDate.isBefore(fromDate)) {
            throw ApiException.badRequest("to 不能早于 from");
        }
        List<HcmRepository.EmployeeRow> employees = resolveEmployees(tenantId, scope, employeeId);
        for (HcmRepository.EmployeeRow employee : employees) {
            ensureExceptions(tenantId, employee, fromDate, toDate);
        }
        Set<String> visible = new LinkedHashSet<>();
        employees.forEach(employee -> visible.add(employee.id()));
        Map<String, HcmRepository.EmployeeNameRow> names = hcmRepository.findAllEmployeeNames(tenantId);
        return repository.findExceptions(tenantId, null, resolvedStatus, fromDate, toDate).stream()
                .filter(row -> visible.contains(row.employeeId()))
                .map(row -> toExceptionView(row, names))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为主键、请求体。
     *
     * @param id 主键
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ExceptionView appeal(String id, AppealRequest request) {
        String tenantId = AttSupport.requireTenant();
        String reason = AttSupport.requireText(request == null ? null : request.reason(), "申诉原因");
        AttRepository.ExceptionRow row = requireException(tenantId, id);
        HcmRepository.EmployeeRow current = AttSupport.currentEmployee(hcmRepository, tenantId)
                .orElseThrow(() -> ApiException.notFound("当前账号未绑定员工档案，无法申诉"));
        if (!row.employeeId().equals(current.id())) {
            throw ApiException.forbidden("只能申诉本人的考勤异常");
        }
        if (!Set.of("OPEN", "REJECTED").contains(row.status())) {
            throw AttSupport.conflict("该考勤异常已申诉或已处理，请刷新后重试");
        }
        if (repository.updateExceptionAppeal(tenantId, id, reason, Instant.now()) == 0) {
            throw AttSupport.conflict("该考勤异常已申诉或已处理，请刷新后重试");
        }
        audit(tenantId, "ATT_EXCEPTION_APPEAL", id, current.name() + " 提交考勤异常申诉：" + reason);
        return toExceptionView(requireException(tenantId, id),
                hcmRepository.findAllEmployeeNames(tenantId));
    }

    /**
     * 解析相关数据，入参依次为主键、请求体。
     *
     * @param id 主键
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ExceptionView resolve(String id, ResolveRequest request) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        AttSupport.requireTeamScope(scope, "处理考勤异常");
        String resolution = AttSupport.requireText(request == null ? null : request.resolution(),
                "处理意见");
        AttRepository.ExceptionRow row = requireException(tenantId, id);
        HcmRepository.EmployeeRow employee = AttSupport.requireEmployee(hcmRepository, tenantId,
                row.employeeId());
        if (!scope.canView(employee)) {
            throw ApiException.forbidden("无权处理该员工的考勤异常");
        }
        HcmRepository.EmployeeRow current = AttSupport.currentEmployee(hcmRepository, tenantId)
                .orElse(null);
        if (current != null && current.id().equals(row.employeeId())) {
            throw ApiException.forbidden("不能处理本人的考勤异常，请由直属上级或 HR 处理");
        }
        if (!Set.of("OPEN", "APPEALED").contains(row.status())) {
            throw AttSupport.conflict("该考勤异常已处理，请刷新后重试");
        }
        boolean accepted = request.accepted() == null || request.accepted();
        String status = accepted ? "RESOLVED" : "REJECTED";
        String operator = AttSupport.currentActor();
        if (repository.updateExceptionResolve(tenantId, id, status, operator, Instant.now(),
                resolution) == 0) {
            throw AttSupport.conflict("该考勤异常已处理，请刷新后重试");
        }
        audit(tenantId, "ATT_EXCEPTION_RESOLVE", id, "处理 " + employee.name() + " 的考勤异常，结果="
                + status + "，意见：" + resolution);
        return toExceptionView(requireException(tenantId, id),
                hcmRepository.findAllEmployeeNames(tenantId));
    }

    // ---------------------------------------------------------------- 团队看板

    /**
     * 处理相关数据，入参依次为业务日期。
     *
     * @param date 业务日期
     *
     * @return 相关数据
     */
    public Team team(String date) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        LocalDate workDate = AttSupport.parseDate(date, "date", LocalDate.now());
        List<HcmRepository.EmployeeRow> employees = AttSupport.visibleEmployees(hcmRepository, scope,
                tenantId, null);
        Map<String, HcmRepository.DepartmentRow> departments = new LinkedHashMap<>();
        hcmRepository.findDepartments(tenantId)
                .forEach(department -> departments.put(department.id(), department));
        Map<String, AttRepository.ShiftRow> shifts = new LinkedHashMap<>();
        repository.findShifts(tenantId).forEach(shift -> shifts.put(shift.id(), shift));
        Map<String, AttRepository.ScheduleRow> schedules = new LinkedHashMap<>();
        repository.findSchedulesByDate(tenantId, workDate)
                .forEach(schedule -> schedules.put(schedule.employeeId(), schedule));
        Map<String, List<AttRepository.ClockRow>> clocksByEmployee = new LinkedHashMap<>();
        repository.findClocksByDate(tenantId, workDate).forEach(clock -> clocksByEmployee
                .computeIfAbsent(clock.employeeId(), key -> new ArrayList<>()).add(clock));
        Map<String, AttRepository.LeaveRow> leaves = new LinkedHashMap<>();
        repository.findApprovedLeavesOn(tenantId, workDate)
                .forEach(leave -> leaves.put(leave.employeeId(), leave));
        LocalDate today = LocalDate.now();
        List<TeamRow> items = new ArrayList<>();
        for (HcmRepository.EmployeeRow employee : employees) {
            AttRepository.ScheduleRow schedule = schedules.get(employee.id());
            AttRepository.ShiftRow shift = schedule == null ? null : shifts.get(schedule.shiftId());
            List<AttRepository.ClockRow> clocks = clocksByEmployee
                    .getOrDefault(employee.id(), List.of());
            AttRepository.LeaveRow leave = leaves.get(employee.id());
            String inTime = null;
            String outTime = null;
            int lateMinutes = 0;
            int earlyMinutes = 0;
            for (AttRepository.ClockRow row : clocks) {
                if ("IN".equals(row.clockType())) {
                    inTime = AttSupport.time(row.clockTime().toLocalTime());
                    lateMinutes = Math.max(lateMinutes, row.lateMinutes());
                } else {
                    outTime = AttSupport.time(row.clockTime().toLocalTime());
                    earlyMinutes = Math.max(earlyMinutes, row.earlyMinutes());
                }
            }
            HcmRepository.DepartmentRow department = employee.departmentId() == null ? null
                    : departments.get(employee.departmentId());
            items.add(new TeamRow(employee.id(), employee.employeeNo(), employee.name(),
                    department == null ? null : department.name(),
                    shift == null ? null : shift.id(), shift == null ? null : shift.name(),
                    shift == null ? null : AttSupport.time(shift.startTime()),
                    shift == null ? null : AttSupport.time(shift.endTime()), inTime, outTime,
                    dailyStatus(shift, clocks, leave, workDate, today), lateMinutes, earlyMinutes,
                    leave == null ? null : leaveTypeName(tenantId, leave.leaveTypeId())));
        }
        return new Team(workDate.toString(), items);
    }

    // ---------------------------------------------------------------- 异常派生

    /**
     * 按排班与打卡派生缺卡/迟到/早退异常，按员工-日期-类型唯一，重复调用幂等。
     */
    public void ensureExceptions(String tenantId, HcmRepository.EmployeeRow employee,
                                 LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            return;
        }
        Map<YearMonth, Boolean> closedCache = new HashMap<>();
        Set<LocalDate> leaveDateSet = new LinkedHashSet<>();
        for (AttRepository.LeaveRow leave : repository.findLeaves(tenantId, employee.id(), "APPROVED",
                from, to)) {
            LocalDate cursor = leave.startDate().isBefore(from) ? from : leave.startDate();
            LocalDate last = leave.endDate().isAfter(to) ? to : leave.endDate();
            while (!cursor.isAfter(last)) {
                leaveDateSet.add(cursor);
                cursor = cursor.plusDays(1);
            }
        }
        Map<LocalDate, List<AttRepository.ClockRow>> clocksByDate = new HashMap<>();
        List<AttRepository.ClockRow> clocks = repository.findClocks(tenantId, employee.id(), from, to);
        clocks.forEach(row -> clocksByDate
                .computeIfAbsent(row.workDate(), key -> new ArrayList<>()).add(row));
        LocalDate today = LocalDate.now();
        for (AttRepository.ScheduleRow schedule : repository.findSchedules(tenantId, employee.id(),
                from, to)) {
            LocalDate date = schedule.date();
            if (!date.isBefore(today) || leaveDateSet.contains(date)
                    || isMonthClosed(tenantId, date, closedCache)) {
                continue;
            }
            List<AttRepository.ClockRow> dayClocks = clocksByDate.getOrDefault(date, List.of());
            boolean hasIn = dayClocks.stream().anyMatch(row -> "IN".equals(row.clockType()));
            boolean hasOut = dayClocks.stream().anyMatch(row -> "OUT".equals(row.clockType()));
            if (!hasIn && !hasOut) {
                ensureException(tenantId, employee, date, "MISSING_CLOCK", "缺少上下班打卡");
            } else if (!hasIn) {
                ensureException(tenantId, employee, date, "MISSING_CLOCK", "缺少上班打卡");
            } else if (!hasOut) {
                ensureException(tenantId, employee, date, "MISSING_CLOCK", "缺少下班打卡");
            }
        }
        for (AttRepository.ClockRow clock : clocks) {
            if (isMonthClosed(tenantId, clock.workDate(), closedCache)) {
                continue;
            }
            if (AttClockRules.LATE.equals(clock.status())) {
                ensureException(tenantId, employee, clock.workDate(), "LATE",
                        "迟到 " + clock.lateMinutes() + " 分钟");
            } else if (AttClockRules.EARLY_LEAVE.equals(clock.status())) {
                ensureException(tenantId, employee, clock.workDate(), "EARLY_LEAVE",
                        "早退 " + clock.earlyMinutes() + " 分钟");
            }
        }
    }

    private void ensureException(String tenantId, HcmRepository.EmployeeRow employee,
                                 LocalDate date, String type, String detail) {
        if (repository.findExceptionByKey(tenantId, employee.id(), date, type).isPresent()) {
            return;
        }
        AttRepository.ExceptionRow row = new AttRepository.ExceptionRow(HcmSupport.newId("ex_"),
                tenantId, employee.id(), date, type, detail, "OPEN", null, null, null, null, null,
                Instant.now(), Instant.now());
        // 并发派生同一异常时由唯一约束兜底跳过（ON CONFLICT DO NOTHING，不中断事务）
        repository.insertException(row);
    }

    private boolean isMonthClosed(String tenantId, LocalDate date,
                                  Map<YearMonth, Boolean> cache) {
        YearMonth month = YearMonth.from(date);
        return cache.computeIfAbsent(month, key -> repository.findMonthClose(tenantId, key.toString())
                .filter(close -> "CLOSED".equals(close.status())).isPresent());
    }

    // ---------------------------------------------------------------- 内部

    private List<HcmRepository.EmployeeRow> resolveEmployees(String tenantId, HcmScope scope,
                                                             String employeeId) {
        if (AttSupport.textOrNull(employeeId) != null) {
            return List.of(AttSupport.targetEmployee(hcmRepository, scope, tenantId, employeeId));
        }
        return AttSupport.visibleEmployees(hcmRepository, scope, tenantId, null);
    }

    private AttRepository.ExceptionRow requireException(String tenantId, String id) {
        return repository.findException(tenantId, id)
                .orElseThrow(() -> ApiException.notFound("考勤异常不存在：" + id));
    }

    private AttRepository.LeaveRow approvedLeaveOn(String tenantId, String employeeId,
                                                   LocalDate date) {
        return repository.findLeaves(tenantId, employeeId, "APPROVED", date, date).stream()
                .filter(leave -> !leave.startDate().isAfter(date) && !leave.endDate().isBefore(date))
                .findFirst().orElse(null);
    }

    private void ensureMonthOpen(String tenantId, LocalDate date) {
        YearMonth month = YearMonth.from(date);
        if (repository.findMonthClose(tenantId, month.toString())
                .filter(close -> "CLOSED".equals(close.status())).isPresent()) {
            throw AttSupport.conflict("月份 " + month + " 已月结锁定，不能继续打卡");
        }
    }

    private String dailyStatus(AttRepository.ShiftRow shift, List<AttRepository.ClockRow> clocks,
                               AttRepository.LeaveRow leave, LocalDate date, LocalDate today) {
        if (leave != null) {
            return "LEAVE";
        }
        if (shift == null) {
            return "REST";
        }
        if (clocks.isEmpty()) {
            return date.isBefore(today) ? "ABSENT" : "NOT_CLOCKED";
        }
        boolean hasIn = clocks.stream().anyMatch(row -> "IN".equals(row.clockType()));
        boolean hasOut = clocks.stream().anyMatch(row -> "OUT".equals(row.clockType()));
        if (!hasIn || !hasOut) {
            return "MISSING_CLOCK";
        }
        if (clocks.stream().anyMatch(row -> row.lateMinutes() > 0)) {
            return "LATE";
        }
        if (clocks.stream().anyMatch(row -> row.earlyMinutes() > 0)) {
            return "EARLY_LEAVE";
        }
        return "COMPLETED";
    }

    private static int max(List<AttRepository.ClockRow> clocks, String type, String field) {
        int value = 0;
        for (AttRepository.ClockRow row : clocks) {
            if (!type.equals(row.clockType())) {
                continue;
            }
            value = Math.max(value, "late".equals(field) ? row.lateMinutes() : row.earlyMinutes());
        }
        return value;
    }

    private static String resolveExceptionStatus(String status) {
        String value = AttSupport.textOrNull(status);
        if (value == null) {
            return "ALL";
        }
        String resolved = value.toUpperCase();
        if (!EXCEPTION_STATUSES.contains(resolved)) {
            throw ApiException.badRequest("状态取值非法：" + status);
        }
        return resolved;
    }

    private String departmentName(String tenantId, String departmentId) {
        if (departmentId == null) {
            return null;
        }
        return hcmRepository.findDepartment(tenantId, departmentId)
                .map(HcmRepository.DepartmentRow::name).orElse(null);
    }

    private String leaveTypeName(String tenantId, String leaveTypeId) {
        if (leaveTypeId == null) {
            return null;
        }
        return repository.findLeaveType(tenantId, leaveTypeId)
                .map(AttRepository.LeaveTypeRow::name).orElse(null);
    }

    private ClockRecord toClockRecord(AttRepository.ClockRow row, String employeeName) {
        return new ClockRecord(row.id(), row.employeeId(), employeeName, row.workDate().toString(),
                row.clockType(), AttSupport.iso(row.clockTime()), row.source(), row.status(),
                row.lateMinutes(), row.earlyMinutes(), row.ip(), row.wifiSsid(), row.latitude(),
                row.longitude(), row.location(), row.locationSource(), row.remark(),
                AttSupport.iso(row.createdAt()));
    }

    private ExceptionView toExceptionView(AttRepository.ExceptionRow row,
                                          Map<String, HcmRepository.EmployeeNameRow> names) {
        HcmRepository.EmployeeNameRow employee = names.get(row.employeeId());
        return new ExceptionView(row.id(), row.employeeId(),
                employee == null ? null : employee.name(), row.workDate().toString(), row.type(),
                exceptionTypeLabel(row.type()), row.detail(), row.status(), row.appealReason(),
                AttSupport.iso(row.appealedAt()), row.resolvedBy(),
                AttSupport.iso(row.resolvedAt()), row.resolution(),
                AttSupport.iso(row.createdAt()));
    }

    static String exceptionTypeLabel(String type) {
        return switch (type) {
            case "LATE" -> "迟到";
            case "EARLY_LEAVE" -> "早退";
            case "MISSING_CLOCK" -> "缺卡";
            default -> type;
        };
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "att_clock",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
