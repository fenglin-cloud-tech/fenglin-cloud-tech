package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.hcm.dao.AttRepository;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dto.AttDtos.CloseResult;
import com.fenglin.cloud.hcm.dto.AttDtos.Summary;
import com.fenglin.cloud.hcm.dto.AttDtos.SummaryRow;
import com.fenglin.cloud.hcm.dto.AttDtos.SummaryTotals;
import com.fenglin.cloud.hcm.event.AttTopics;

/**
 * 月度考勤汇总与月结：出勤天数、迟到/早退/缺勤/请假/加班统计，月结后锁定并发布
 * {@code fl.hcm.attendance.monthly_closed.v1} 供薪酬核算消费。
 */
@Service
public class AttSummaryService {

    private final AttRepository repository;
    private final HcmRepository hcmRepository;
    private final HcmScopeResolver scopeResolver;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public AttSummaryService(AttRepository repository, HcmRepository hcmRepository,
                             HcmScopeResolver scopeResolver, DomainEventPublisher eventPublisher,
                             AuditClient auditClient) {
        this.repository = repository;
        this.hcmRepository = hcmRepository;
        this.scopeResolver = scopeResolver;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为业务期间、员工标识、departmentId 入参。
     *
     * @param month 业务期间
     *
     * @param employeeId 员工标识
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    public Summary summary(String month, String employeeId, String departmentId) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        YearMonth yearMonth = AttSupport.parseMonth(month, "month", YearMonth.now());
        AttRepository.MonthCloseRow close = repository.findMonthClose(tenantId,
                yearMonth.toString()).orElse(null);
        boolean closed = close != null && "CLOSED".equals(close.status());
        List<HcmRepository.EmployeeRow> employees = resolveEmployees(tenantId, scope, employeeId,
                departmentId);
        Map<String, HcmRepository.EmployeeNameRow> names = hcmRepository.findAllEmployeeNames(tenantId);
        Map<String, HcmRepository.DepartmentRow> departments = departmentMap(tenantId);
        MonthContext context = loadContext(tenantId, yearMonth);
        List<SummaryRow> rows = new ArrayList<>();
        for (HcmRepository.EmployeeRow employee : employees) {
            AttRepository.SummaryRow persisted = closed
                    ? repository.findMonthSummary(tenantId, employee.id(), yearMonth.toString())
                    .orElse(null) : null;
            if (persisted != null) {
                rows.add(toSummaryRow(persisted, employee, names, departments));
            } else {
                rows.add(compute(employee, yearMonth, closed, names, departments, context));
            }
        }
        SummaryTotals totals = totals(rows);
        return new Summary(yearMonth.toString(), closed ? "CLOSED" : "OPEN",
                close == null ? null : AttSupport.iso(close.closedAt()),
                close == null ? null : close.closedBy(), rows, totals);
    }

    /**
     * 关闭相关数据，入参依次为业务期间、说明。
     *
     * @param month 业务期间
     *
     * @param comment 说明
     *
     * @return 相关数据
     */
    @Transactional
    public CloseResult close(String month, String comment) {
        String tenantId = AttSupport.requireTenant();
        YearMonth yearMonth = AttSupport.parseMonth(month, "month", null);
        YearMonth current = YearMonth.now();
        if (yearMonth.isAfter(current)) {
            throw ApiException.badRequest("不能对未结束的月份执行月结：" + yearMonth);
        }
        AttRepository.MonthCloseRow existing = repository.findMonthClose(tenantId,
                yearMonth.toString()).orElse(null);
        if (existing != null && "CLOSED".equals(existing.status())) {
            throw AttSupport.conflict("月份 " + yearMonth + " 已月结锁定");
        }
        List<HcmRepository.EmployeeRow> employees = hcmRepository.findEmployees(tenantId, "ALL", null,
                null, null, null, "EMPLOYED", 500, 0);
        Map<String, HcmRepository.EmployeeNameRow> names = hcmRepository.findAllEmployeeNames(tenantId);
        Map<String, HcmRepository.DepartmentRow> departments = departmentMap(tenantId);
        MonthContext context = loadContext(tenantId, yearMonth);
        Instant now = Instant.now();
        String operator = AttSupport.currentActor();
        List<SummaryRow> rows = new ArrayList<>();
        for (HcmRepository.EmployeeRow employee : employees) {
            SummaryRow row = compute(employee, yearMonth, true, names, departments, context);
            AttRepository.SummaryRow persisted = new AttRepository.SummaryRow(tenantId,
                    employee.id(), yearMonth.toString(), row.workDays(), row.presentDays(),
                    row.lateCount(), row.earlyCount(), row.absentDays(), row.leaveDays(),
                    row.overtimeHours(), "CLOSED", now, operator);
            AttRepository.SummaryRow exists = repository
                    .findMonthSummary(tenantId, employee.id(), yearMonth.toString()).orElse(null);
            if (exists == null) {
                repository.insertMonthSummary(persisted);
            } else {
                repository.updateMonthSummary(persisted);
            }
            rows.add(new SummaryRow(row.employeeId(), row.employeeNo(), row.employeeName(),
                    row.departmentName(), row.workDays(), row.presentDays(), row.lateCount(),
                    row.earlyCount(), row.absentDays(), row.leaveDays(), row.overtimeHours(),
                    "CLOSED"));
        }
        repository.insertMonthClose(new AttRepository.MonthCloseRow(tenantId, yearMonth.toString(),
                "CLOSED", rows.size(), now, operator));
        SummaryTotals totals = totals(rows);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("month", yearMonth.toString());
        payload.put("employeeCount", totals.employeeCount());
        payload.put("workDays", totals.workDays());
        payload.put("presentDays", totals.presentDays());
        payload.put("lateCount", totals.lateCount());
        payload.put("earlyCount", totals.earlyCount());
        payload.put("absentDays", totals.absentDays());
        payload.put("leaveDays", totals.leaveDays());
        payload.put("overtimeHours", totals.overtimeHours());
        payload.put("closedBy", operator);
        payload.put("closedAt", now.toString());
        eventPublisher.publish(AttTopics.MONTHLY_CLOSED, AttTopics.MONTHLY_CLOSED, payload);
        audit(tenantId, "ATT_MONTH_CLOSE", yearMonth.toString(), "月结 " + yearMonth + "，员工 "
                + rows.size() + " 人，请假 " + totals.leaveDays() + " 天，加班 "
                + totals.overtimeHours() + " 小时" + (AttSupport.textOrNull(comment) == null ? ""
                : "，备注：" + comment.trim()));
        return new CloseResult(yearMonth.toString(), "CLOSED", rows.size(), totals,
                AttSupport.iso(now), operator, AttSupport.textOrNull(comment));
    }

    // ---------------------------------------------------------------- 服务间口径

    /**
     * 薪酬域内部口径：返回当月每名在职员工的应出勤、缺勤、请假（含无薪假）与加班小时。
     * 不做数据范围裁剪，由调用方（薪酬服务）按租户拉取；月结已关闭时返回月结快照。
     */
    public Map<String, Object> payrollSummaries(String tenantId, YearMonth yearMonth) {
        AttRepository.MonthCloseRow close = repository.findMonthClose(tenantId,
                yearMonth.toString()).orElse(null);
        boolean closed = close != null && "CLOSED".equals(close.status());
        List<HcmRepository.EmployeeRow> employees = hcmRepository.findEmployees(tenantId, "ALL",
                null, null, null, null, "EMPLOYED", 500, 0);
        Map<String, HcmRepository.EmployeeNameRow> names = hcmRepository.findAllEmployeeNames(tenantId);
        Map<String, HcmRepository.DepartmentRow> departments = departmentMap(tenantId);
        MonthContext context = loadContext(tenantId, yearMonth);
        Map<String, Boolean> paidLeaveTypes = new LinkedHashMap<>();
        for (AttRepository.LeaveTypeRow type : repository.findLeaveTypes(tenantId)) {
            paidLeaveTypes.put(type.id(), type.paid());
        }
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (HcmRepository.EmployeeRow employee : employees) {
            SummaryRow row;
            if (closed) {
                AttRepository.SummaryRow persisted = repository
                        .findMonthSummary(tenantId, employee.id(), yearMonth.toString())
                        .orElse(null);
                row = persisted == null ? compute(employee, yearMonth, true, names, departments,
                        context) : toSummaryRow(persisted, employee, names, departments);
            } else {
                row = compute(employee, yearMonth, false, names, departments, context);
            }
            BigDecimal unpaidLeaveDays = AttSupport.ZERO;
            for (AttRepository.LeaveRow leave : context.leaves()
                    .getOrDefault(employee.id(), List.of())) {
                if (Boolean.FALSE.equals(paidLeaveTypes.get(leave.leaveTypeId()))) {
                    unpaidLeaveDays = unpaidLeaveDays.add(AttClockRules.overlapBusinessDays(
                            leave.startDate(), leave.endDate(), start, end));
                }
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("employeeId", row.employeeId());
            item.put("employeeNo", row.employeeNo());
            item.put("employeeName", row.employeeName());
            item.put("workDays", row.workDays());
            item.put("presentDays", row.presentDays());
            item.put("absentDays", row.absentDays());
            item.put("leaveDays", row.leaveDays());
            item.put("unpaidLeaveDays", unpaidLeaveDays);
            item.put("overtimeHours", row.overtimeHours());
            item.put("monthClosed", closed);
            rows.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("month", yearMonth.toString());
        result.put("closed", closed);
        result.put("employees", rows);
        return result;
    }

    // ---------------------------------------------------------------- 计算

    /**
     * 一次批量加载整月排班、打卡、异常、请假与加班，避免按员工逐条查询形成 N+1。
     */
    private MonthContext loadContext(String tenantId, YearMonth yearMonth) {
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();
        return new MonthContext(groupByEmployee(repository.findSchedulesBetween(tenantId, start, end),
                AttRepository.ScheduleRow::employeeId),
                groupByEmployee(repository.findClocksBetween(tenantId, start, end),
                        AttRepository.ClockRow::employeeId),
                groupByEmployee(repository.findExceptions(tenantId, null, null, start, end),
                        AttRepository.ExceptionRow::employeeId),
                groupByEmployee(repository.findLeaves(tenantId, null, "APPROVED", start, end),
                        AttRepository.LeaveRow::employeeId),
                groupByEmployee(repository.findOvertimes(tenantId, null, "APPROVED", start, end),
                        AttRepository.OvertimeRow::employeeId));
    }

    private static <T> Map<String, List<T>> groupByEmployee(List<T> rows,
                                                            Function<T, String>
                                                                    key) {
        Map<String, List<T>> grouped = new LinkedHashMap<>();
        for (T row : rows) {
            grouped.computeIfAbsent(key.apply(row), ignored -> new ArrayList<>()).add(row);
        }
        return grouped;
    }

    private SummaryRow compute(HcmRepository.EmployeeRow employee,
                               YearMonth yearMonth, boolean closed,
                               Map<String, HcmRepository.EmployeeNameRow> names,
                               Map<String, HcmRepository.DepartmentRow> departments,
                               MonthContext context) {
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();
        LocalDate today = LocalDate.now();
        // 月中月结时只统计截至当天的应出勤，避免把未来排班计入缺勤，保证月结前后口径一致。
        LocalDate expectedEnd = today.isBefore(end) ? today : end;
        List<AttRepository.ScheduleRow> schedules = context.schedules()
                .getOrDefault(employee.id(), List.of());
        int workDays = schedules.size();
        int expected = (int) schedules.stream()
                .filter(schedule -> !schedule.date().isAfter(expectedEnd)).count();
        List<AttRepository.ClockRow> clocks = context.clocks()
                .getOrDefault(employee.id(), List.of()).stream()
                .filter(clock -> !clock.workDate().isAfter(expectedEnd)).toList();
        Set<LocalDate> present = new LinkedHashSet<>();
        Set<LocalDate> lateDates = new LinkedHashSet<>();
        Set<LocalDate> earlyDates = new LinkedHashSet<>();
        for (AttRepository.ClockRow clock : clocks) {
            present.add(clock.workDate());
            if (clock.lateMinutes() > 0) {
                lateDates.add(clock.workDate());
            }
            if (clock.earlyMinutes() > 0) {
                earlyDates.add(clock.workDate());
            }
        }
        Set<LocalDate> waivedLate = new LinkedHashSet<>();
        Set<LocalDate> waivedEarly = new LinkedHashSet<>();
        for (AttRepository.ExceptionRow exception : context.exceptions()
                .getOrDefault(employee.id(), List.of())) {
            if (!"RESOLVED".equals(exception.status())) {
                continue;
            }
            if ("LATE".equals(exception.type())) {
                waivedLate.add(exception.workDate());
            } else if ("EARLY_LEAVE".equals(exception.type())) {
                waivedEarly.add(exception.workDate());
            }
        }
        int lateCount = (int) lateDates.stream().filter(date -> !waivedLate.contains(date)).count();
        int earlyCount = (int) earlyDates.stream().filter(date -> !waivedEarly.contains(date)).count();
        BigDecimal leaveDays = AttSupport.ZERO;
        for (AttRepository.LeaveRow leave : context.leaves().getOrDefault(employee.id(), List.of())) {
            leaveDays = leaveDays.add(AttClockRules.overlapBusinessDays(leave.startDate(),
                    leave.endDate(), start, end));
        }
        BigDecimal overtimeHours = AttSupport.ZERO;
        for (AttRepository.OvertimeRow overtime : context.overtimes()
                .getOrDefault(employee.id(), List.of())) {
            overtimeHours = overtimeHours.add(overtime.hours());
        }
        BigDecimal absent = BigDecimal.valueOf(Math.max(0, expected - present.size()))
                .subtract(leaveDays).max(BigDecimal.ZERO);
        HcmRepository.EmployeeNameRow name = names.get(employee.id());
        HcmRepository.DepartmentRow department = employee.departmentId() == null ? null
                : departments.get(employee.departmentId());
        return new SummaryRow(employee.id(), employee.employeeNo(),
                name == null ? employee.name() : name.name(),
                department == null ? null : department.name(), workDays, present.size(), lateCount,
                earlyCount, absent, leaveDays, overtimeHours, closed ? "CLOSED" : "OPEN");
    }

    private record MonthContext(Map<String, List<AttRepository.ScheduleRow>> schedules,
                                Map<String, List<AttRepository.ClockRow>> clocks,
                                Map<String, List<AttRepository.ExceptionRow>> exceptions,
                                Map<String, List<AttRepository.LeaveRow>> leaves,
                                Map<String, List<AttRepository.OvertimeRow>> overtimes) {
    }

    private SummaryRow toSummaryRow(AttRepository.SummaryRow row,
                                    HcmRepository.EmployeeRow employee,
                                    Map<String, HcmRepository.EmployeeNameRow> names,
                                    Map<String, HcmRepository.DepartmentRow> departments) {
        HcmRepository.EmployeeNameRow name = names.get(row.employeeId());
        HcmRepository.DepartmentRow department = employee.departmentId() == null ? null
                : departments.get(employee.departmentId());
        return new SummaryRow(row.employeeId(), employee.employeeNo(),
                name == null ? employee.name() : name.name(),
                department == null ? null : department.name(), row.workDays(), row.presentDays(),
                row.lateCount(), row.earlyCount(), row.absentDays(), row.leaveDays(),
                row.overtimeHours(), row.status());
    }

    private List<HcmRepository.EmployeeRow> resolveEmployees(String tenantId, HcmScope scope,
                                                             String employeeId, String departmentId) {
        if (AttSupport.textOrNull(employeeId) != null) {
            return List.of(AttSupport.targetEmployee(hcmRepository, scope, tenantId, employeeId));
        }
        return AttSupport.visibleEmployees(hcmRepository, scope, tenantId,
                AttSupport.textOrNull(departmentId));
    }

    private Map<String, HcmRepository.DepartmentRow> departmentMap(String tenantId) {
        Map<String, HcmRepository.DepartmentRow> departments = new LinkedHashMap<>();
        hcmRepository.findDepartments(tenantId)
                .forEach(department -> departments.put(department.id(), department));
        return departments;
    }

    static SummaryTotals totals(List<SummaryRow> rows) {
        int workDays = 0;
        int presentDays = 0;
        int lateCount = 0;
        int earlyCount = 0;
        BigDecimal absentDays = AttSupport.ZERO;
        BigDecimal leaveDays = AttSupport.ZERO;
        BigDecimal overtimeHours = AttSupport.ZERO;
        for (SummaryRow row : rows) {
            workDays += row.workDays();
            presentDays += row.presentDays();
            lateCount += row.lateCount();
            earlyCount += row.earlyCount();
            absentDays = absentDays.add(row.absentDays());
            leaveDays = leaveDays.add(row.leaveDays());
            overtimeHours = overtimeHours.add(row.overtimeHours());
        }
        return new SummaryTotals(rows.size(), workDays, presentDays, lateCount, earlyCount,
                absentDays, leaveDays, overtimeHours);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "att_month",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
