package com.fenglin.cloud.hcm.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.hcm.dao.AttRepository;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dto.AttDtos.Schedule;
import com.fenglin.cloud.hcm.dto.AttDtos.ScheduleRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.Shift;
import com.fenglin.cloud.hcm.dto.AttDtos.ShiftRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.Template;

/**
 * 班次与排班：班次维护、按员工或部门排班、排班模板查询与排班日历回显。
 * 排班按员工-日期唯一，重复排班执行覆盖更新；已月结月份禁止再调整排班。
 */
@Service
public class AttScheduleService {

    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final Set<String> SOURCES = Set.of("MANUAL", "TEMPLATE", "DEPARTMENT");

    private final AttRepository repository;
    private final HcmRepository hcmRepository;
    private final HcmScopeResolver scopeResolver;
    private final AuditClient auditClient;

    public AttScheduleService(AttRepository repository, HcmRepository hcmRepository,
                              HcmScopeResolver scopeResolver, AuditClient auditClient) {
        this.repository = repository;
        this.hcmRepository = hcmRepository;
        this.scopeResolver = scopeResolver;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 班次

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<Shift> shifts() {
        String tenantId = AttSupport.requireTenant();
        return repository.findShifts(tenantId).stream().map(this::toShift).toList();
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<Template> templates() {
        String tenantId = AttSupport.requireTenant();
        Map<String, AttRepository.ShiftRow> shifts = shiftMap(tenantId);
        return repository.findTemplates(tenantId).stream()
                .map(row -> new Template(row.id(), row.code(), row.name(), row.shiftId(),
                        shiftName(shifts, row.shiftId()), row.workdays()))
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
    public Shift createShift(ShiftRequest request) {
        String tenantId = AttSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String code = AttSupport.requireText(request.code(), "班次编码");
        if (repository.shiftCodeExists(tenantId, code, null)) {
            throw AttSupport.conflict("班次编码已存在：" + code);
        }
        String name = AttSupport.requireText(request.name(), "班次名称");
        AttRepository.ShiftRow row = new AttRepository.ShiftRow(HcmSupport.newId("shift_"), tenantId,
                code, name, AttSupport.parseTime(request.startTime(), "上班时间"),
                AttSupport.parseTime(request.endTime(), "下班时间"),
                AttSupport.intValue(request.breakMinutes(), 60, "休息分钟数", 0, 180),
                AttSupport.intValue(request.flexMinutes(), 0, "弹性分钟数", 0, 240),
                AttSupport.intValue(request.lateGraceMinutes(), 0, "迟到宽限分钟数", 0, 120),
                AttSupport.intValue(request.earlyGraceMinutes(), 0, "早退宽限分钟数", 0, 120),
                status(request.status(), "ACTIVE"));
        repository.insertShift(row);
        audit(tenantId, "ATT_SHIFT_CREATE", row.id(), "新建班次 " + code + " " + name);
        return toShift(row);
    }

    /**
     * 更新相关数据，入参依次为shiftId 入参、请求体。
     *
     * @param shiftId shiftId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Shift updateShift(String shiftId, ShiftRequest request) {
        String tenantId = AttSupport.requireTenant();
        if (request == null || AttSupport.textOrNull(shiftId) == null) {
            throw ApiException.badRequest("缺少班次 ID");
        }
        AttRepository.ShiftRow existing = repository.findShift(tenantId, shiftId)
                .orElseThrow(() -> ApiException.notFound("班次不存在：" + shiftId));
        String name = AttSupport.requireText(request.name(), "班次名称");
        repository.updateShift(tenantId, existing.id(), name,
                AttSupport.parseTime(request.startTime(), "上班时间"),
                AttSupport.parseTime(request.endTime(), "下班时间"),
                AttSupport.intValue(request.breakMinutes(), existing.breakMinutes(), "休息分钟数", 0, 180),
                AttSupport.intValue(request.flexMinutes(), existing.flexMinutes(), "弹性分钟数", 0, 240),
                AttSupport.intValue(request.lateGraceMinutes(), existing.lateGraceMinutes(),
                        "迟到宽限分钟数", 0, 120),
                AttSupport.intValue(request.earlyGraceMinutes(), existing.earlyGraceMinutes(),
                        "早退宽限分钟数", 0, 120),
                status(request.status(), existing.status()));
        AttRepository.ShiftRow updated = repository.findShift(tenantId, existing.id())
                .orElseThrow(() -> ApiException.notFound("班次不存在：" + request.id()));
        audit(tenantId, "ATT_SHIFT_UPDATE", updated.id(), "更新班次 " + updated.code()
                + " " + updated.name());
        return toShift(updated);
    }

    // ---------------------------------------------------------------- 排班

    /**
     * 处理相关数据，入参依次为员工标识、departmentId 入参、起始时间、截止时间。
     *
     * @param employeeId 员工标识
     *
     * @param departmentId departmentId 入参
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<Schedule> schedules(String employeeId, String departmentId, String from, String to) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        LocalDate fromDate = AttSupport.parseDate(from, "from", LocalDate.now().withDayOfMonth(1));
        LocalDate toDate = AttSupport.parseDate(to, "to", fromDate.withDayOfMonth(
                fromDate.lengthOfMonth()));
        if (toDate.isBefore(fromDate)) {
            throw ApiException.badRequest("to 不能早于 from");
        }
        List<HcmRepository.EmployeeRow> employees = resolveEmployees(tenantId, scope, employeeId,
                departmentId);
        Map<String, AttRepository.ShiftRow> shifts = shiftMap(tenantId);
        Map<String, HcmRepository.DepartmentRow> departments = departmentMap(tenantId);
        List<Schedule> items = new ArrayList<>();
        for (HcmRepository.EmployeeRow employee : employees) {
            for (AttRepository.ScheduleRow row : repository.findSchedules(tenantId, employee.id(),
                    fromDate, toDate)) {
                items.add(toSchedule(row, employee, shifts, departments));
            }
        }
        items.sort((a, b) -> {
            int compare = a.date().compareTo(b.date());
            return compare != 0 ? compare : a.employeeId().compareTo(b.employeeId());
        });
        return items;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public List<Schedule> createSchedules(ScheduleRequest request) {
        String tenantId = AttSupport.requireTenant();
        HcmScope scope = scopeResolver.resolve(tenantId);
        AttSupport.requireTeamScope(scope, "维护排班");
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        LocalDate startDate = AttSupport.parseDate(request.startDate(), "startDate");
        LocalDate endDate = AttSupport.parseDate(request.endDate(), "endDate");
        if (endDate.isBefore(startDate)) {
            throw ApiException.badRequest("排班结束日期不能早于开始日期");
        }
        if (startDate.plusDays(62).isBefore(endDate)) {
            throw ApiException.badRequest("单次排班区间不能超过 63 天");
        }

        AttRepository.TemplateRow template = AttSupport.textOrNull(request.templateId()) == null
                ? null : repository.findTemplate(tenantId, request.templateId())
                .orElseThrow(() -> ApiException.notFound("排班模板不存在：" + request.templateId()));
        String shiftId = template != null ? template.shiftId()
                : AttSupport.requireText(request.shiftId(), "班次");
        AttRepository.ShiftRow shift = repository.findShift(tenantId, shiftId)
                .orElseThrow(() -> ApiException.notFound("班次不存在：" + shiftId));
        if (!"ACTIVE".equals(shift.status())) {
            throw ApiException.badRequest("班次已停用：" + shift.code());
        }
        Set<Integer> workdays = resolveWorkdays(request.workdays(), template);
        String source = resolveSource(request.source(), template,
                AttSupport.textOrNull(request.departmentId()) != null);

        List<HcmRepository.EmployeeRow> employees = resolveEmployees(tenantId, scope,
                request.employeeId(), request.departmentId());
        if (employees.isEmpty()) {
            throw ApiException.badRequest("排班范围内没有在职员工");
        }
        ensureMonthsOpen(tenantId, startDate, endDate);

        Map<String, AttRepository.ShiftRow> shifts = shiftMap(tenantId);
        Map<String, HcmRepository.DepartmentRow> departments = departmentMap(tenantId);
        List<Schedule> items = new ArrayList<>();
        for (HcmRepository.EmployeeRow employee : employees) {
            LocalDate cursor = startDate;
            while (!cursor.isAfter(endDate)) {
                if (workdays.contains(cursor.getDayOfWeek().getValue())) {
                    AttRepository.ScheduleRow existing = repository
                            .findSchedule(tenantId, employee.id(), cursor).orElse(null);
                    if (existing == null) {
                        AttRepository.ScheduleRow row = new AttRepository.ScheduleRow(
                                HcmSupport.newId("sch_"), tenantId, employee.id(), shiftId, cursor,
                                source, template == null ? null : template.id(),
                                AttSupport.textOrNull(request.departmentId()), "ACTIVE");
                        repository.insertSchedule(row);
                        items.add(toSchedule(row, employee, shifts, departments));
                    } else {
                        repository.updateSchedule(tenantId, employee.id(), cursor, shiftId, source,
                                template == null ? null : template.id(),
                                AttSupport.textOrNull(request.departmentId()));
                        items.add(toSchedule(new AttRepository.ScheduleRow(existing.id(), tenantId,
                                employee.id(), shiftId, cursor, source,
                                template == null ? null : template.id(),
                                AttSupport.textOrNull(request.departmentId()), "ACTIVE"),
                                employee, shifts, departments));
                    }
                }
                cursor = cursor.plusDays(1);
            }
        }
        audit(tenantId, "ATT_SCHEDULE_WRITE", null, "排班 " + startDate + " 至 " + endDate
                + "，班次=" + shift.name() + "，员工 " + employees.size() + " 人，生成 " + items.size() + " 条");
        return items;
    }

    // ---------------------------------------------------------------- 内部

    AttRepository.ShiftRow requireShift(String tenantId, String shiftId) {
        return repository.findShift(tenantId, shiftId)
                .orElseThrow(() -> ApiException.notFound("班次不存在：" + shiftId));
    }

    Map<String, AttRepository.ShiftRow> shiftMap(String tenantId) {
        Map<String, AttRepository.ShiftRow> shifts = new LinkedHashMap<>();
        repository.findShifts(tenantId).forEach(shift -> shifts.put(shift.id(), shift));
        return shifts;
    }

    Map<String, HcmRepository.DepartmentRow> departmentMap(String tenantId) {
        Map<String, HcmRepository.DepartmentRow> departments = new LinkedHashMap<>();
        hcmRepository.findDepartments(tenantId)
                .forEach(department -> departments.put(department.id(), department));
        return departments;
    }

    private List<HcmRepository.EmployeeRow> resolveEmployees(String tenantId, HcmScope scope,
                                                             String employeeId, String departmentId) {
        if (AttSupport.textOrNull(employeeId) != null) {
            return List.of(AttSupport.targetEmployee(hcmRepository, scope, tenantId, employeeId));
        }
        String resolvedDepartment = AttSupport.textOrNull(departmentId);
        if (resolvedDepartment == null) {
            throw ApiException.badRequest("请指定员工或部门");
        }
        HcmRepository.DepartmentRow department = hcmRepository
                .findDepartment(tenantId, resolvedDepartment)
                .orElseThrow(() -> ApiException.notFound("部门不存在：" + resolvedDepartment));
        if (!scope.canAccessDepartment(department.path())) {
            throw ApiException.forbidden("无权为该部门排班");
        }
        return AttSupport.visibleEmployees(hcmRepository, scope, tenantId, resolvedDepartment);
    }

    private void ensureMonthsOpen(String tenantId, LocalDate startDate, LocalDate endDate) {
        YearMonth cursor = YearMonth.from(startDate);
        YearMonth last = YearMonth.from(endDate);
        while (!cursor.isAfter(last)) {
            if (repository.findMonthClose(tenantId, cursor.toString())
                    .filter(close -> "CLOSED".equals(close.status())).isPresent()) {
                throw AttSupport.conflict("月份 " + cursor + " 已月结锁定，不能调整排班");
            }
            cursor = cursor.plusMonths(1);
        }
    }

    private static Set<Integer> resolveWorkdays(List<Integer> requested,
                                                AttRepository.TemplateRow template) {
        Set<Integer> days = new LinkedHashSet<>();
        List<Integer> source = requested;
        if (source == null || source.isEmpty()) {
            if (template == null) {
                return new LinkedHashSet<>(List.of(1, 2, 3, 4, 5));
            }
            for (String part : template.workdays().split(",")) {
                if (!part.isBlank()) {
                    days.add(Integer.parseInt(part.trim()));
                }
            }
            return days;
        }
        for (Integer day : source) {
            if (day == null || day < 1 || day > 7) {
                throw ApiException.badRequest("workdays 取值必须为 1-7（周一至周日）");
            }
            days.add(day);
        }
        return days;
    }

    private static String resolveSource(String requested, AttRepository.TemplateRow template,
                                        boolean department) {
        String value = AttSupport.textOrNull(requested);
        if (value == null) {
            if (template != null) {
                return "TEMPLATE";
            }
            return department ? "DEPARTMENT" : "MANUAL";
        }
        String resolved = value.toUpperCase();
        if (!SOURCES.contains(resolved)) {
            throw ApiException.badRequest("排班来源非法：" + requested);
        }
        return resolved;
    }

    private static String status(String requested, String fallback) {
        String value = AttSupport.textOrNull(requested);
        if (value == null) {
            return fallback;
        }
        String resolved = value.toUpperCase();
        if (!STATUSES.contains(resolved)) {
            throw ApiException.badRequest("状态非法：" + requested);
        }
        return resolved;
    }

    private Shift toShift(AttRepository.ShiftRow row) {
        return new Shift(row.id(), row.code(), row.name(), AttSupport.time(row.startTime()),
                AttSupport.time(row.endTime()), row.breakMinutes(), row.flexMinutes(),
                row.lateGraceMinutes(), row.earlyGraceMinutes(), row.status(),
                AttClockRules.workHours(row.startTime(), row.endTime(), row.breakMinutes()));
    }

    private Schedule toSchedule(AttRepository.ScheduleRow row, HcmRepository.EmployeeRow employee,
                                Map<String, AttRepository.ShiftRow> shifts,
                                Map<String, HcmRepository.DepartmentRow> departments) {
        AttRepository.ShiftRow shift = shifts.get(row.shiftId());
        HcmRepository.DepartmentRow department = employee.departmentId() == null ? null
                : departments.get(employee.departmentId());
        return new Schedule(row.id(), row.employeeId(), employee.name(), employee.departmentId(),
                department == null ? null : department.name(), row.date().toString(), row.shiftId(),
                shift == null ? null : shift.name(),
                shift == null ? null : AttSupport.time(shift.startTime()),
                shift == null ? null : AttSupport.time(shift.endTime()), row.source());
    }

    private static String shiftName(Map<String, AttRepository.ShiftRow> shifts, String shiftId) {
        AttRepository.ShiftRow shift = shifts.get(shiftId);
        return shift == null ? null : shift.name();
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "att_schedule",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}
