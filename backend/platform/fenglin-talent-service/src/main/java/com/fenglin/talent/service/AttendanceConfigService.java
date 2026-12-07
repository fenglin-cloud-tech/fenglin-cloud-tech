package com.fenglin.talent.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.talent.TalentErrorCode;
import com.fenglin.talent.mapper.AttendanceScheduleMapper;
import com.fenglin.talent.mapper.EmployeeMapper;
import com.fenglin.talent.support.Rows;
import com.fenglin.talent.support.TalentAudit;
import com.fenglin.talent.support.TalentContext;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceRuleRequest;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceRuleView;
import com.fenglin.talent.web.dto.TalentDtos.ShiftAssignmentRequest;
import com.fenglin.talent.web.dto.TalentDtos.ShiftAssignmentView;
import com.fenglin.talent.web.dto.TalentDtos.WorkShiftRequest;
import com.fenglin.talent.web.dto.TalentDtos.WorkShiftView;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 考勤配置：班次、排班计划与考勤规则的维护，并为打卡提供按排班解析的班次/规则快照。
 */
@Service
public class AttendanceConfigService {

    private static final Set<String> SHIFT_STATUSES = Set.of("ACTIVE", "INACTIVE");
    private static final Set<String> SCHEDULE_STATUSES = Set.of("PLANNED", "CANCELED");
    private static final Set<String> MISSING_POLICIES = Set.of("EXCEPTION", "ABSENT");

    private final AttendanceScheduleMapper scheduleMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeBindingService employeeBindingService;
    private final TalentAudit audit;

    public AttendanceConfigService(AttendanceScheduleMapper scheduleMapper, EmployeeMapper employeeMapper,
                                   EmployeeBindingService employeeBindingService, TalentAudit audit) {
        this.scheduleMapper = scheduleMapper;
        this.employeeMapper = employeeMapper;
        this.employeeBindingService = employeeBindingService;
        this.audit = audit;
    }

    /**
     * 打卡日解析结果：shiftId/时间可空（未排班时回退到租户默认作息），规则字段始终给出。
     */
    public record ShiftPlan(Long shiftId, Long ruleId, LocalTime start, LocalTime end, boolean crossDay,
                            int breakMinutes, int lateGraceMinutes, int earlyGraceMinutes,
                            String missingCardPolicy, int makeupLimitMonthly) {

        public boolean scheduled() {
            return start != null && end != null;
        }
    }

    // ---------- 班次 ----------

    @Transactional(readOnly = true)
    public List<WorkShiftView> shifts(String status, String keyword) {
        return scheduleMapper.listShifts(TalentContext.tenantId(), blankToNull(status), blankToNull(keyword))
                .stream().map(this::toShiftView).toList();
    }

    @Transactional
    public WorkShiftView createShift(WorkShiftRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        String code = requireText(request == null ? null : request.code(), "班次编码不能为空");
        String name = requireText(request.name(), "班次名称不能为空");
        LocalTime start = parseTime(request.workStart(), "上班时间格式必须为 HH:mm");
        LocalTime end = parseTime(request.workEnd(), "下班时间格式必须为 HH:mm");
        boolean crossDay = Boolean.TRUE.equals(request.crossDay());
        if (!crossDay && !end.isAfter(start)) {
            throw new BizException(TalentErrorCode.ATTENDANCE_SHIFT_INVALID, "非跨天班次的下班时间必须晚于上班时间");
        }
        int breakMinutes = nonNegative(request.breakMinutes(), 0, "休息分钟数不能为负");
        int lateGrace = nonNegative(request.lateGraceMinutes(), 0, "迟到宽限不能为负");
        int earlyGrace = nonNegative(request.earlyGraceMinutes(), 0, "早退宽限不能为负");
        String status = statusOrDefault(request.status(), SHIFT_STATUSES, "班次状态必须为 ACTIVE/INACTIVE");
        long id = IdWorker.getId();
        try {
            scheduleMapper.insertShift(id, tenantId, code, name, start, end, crossDay ? 1 : 0, breakMinutes,
                    lateGrace, earlyGrace, status, userId);
        } catch (DuplicateKeyException ex) {
            throw new BizException(TalentErrorCode.ATTENDANCE_SHIFT_INVALID, "班次编码已存在");
        }
        audit.publish("TALENT_WORK_SHIFT_CREATED", "CREATE", "talent_work_shift", id, "LOW");
        return toShiftView(requireShift(tenantId, id));
    }

    @Transactional
    public WorkShiftView updateShift(long id, WorkShiftRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        Map<String, Object> current = requireShift(tenantId, id);
        String code = requireText(request == null ? null : request.code(), "班次编码不能为空");
        String name = requireText(request.name(), "班次名称不能为空");
        LocalTime start = parseTime(request.workStart(), "上班时间格式必须为 HH:mm");
        LocalTime end = parseTime(request.workEnd(), "下班时间格式必须为 HH:mm");
        boolean crossDay = Boolean.TRUE.equals(request.crossDay());
        if (!crossDay && !end.isAfter(start)) {
            throw new BizException(TalentErrorCode.ATTENDANCE_SHIFT_INVALID, "非跨天班次的下班时间必须晚于上班时间");
        }
        Integer version = request.version() == null ? Rows.intg(current, "version") : request.version();
        try {
            int updated = scheduleMapper.updateShift(tenantId, id, code, name, start, end, crossDay ? 1 : 0,
                    nonNegative(request.breakMinutes(), 0, "休息分钟数不能为负"),
                    nonNegative(request.lateGraceMinutes(), 0, "迟到宽限不能为负"),
                    nonNegative(request.earlyGraceMinutes(), 0, "早退宽限不能为负"),
                    statusOrDefault(request.status(), SHIFT_STATUSES, "班次状态必须为 ACTIVE/INACTIVE"),
                    userId, version);
            if (updated == 0) {
                throw new BizException(TalentErrorCode.STATE_CONFLICT, "班次已被修改，请刷新后重试");
            }
        } catch (DuplicateKeyException ex) {
            throw new BizException(TalentErrorCode.ATTENDANCE_SHIFT_INVALID, "班次编码已存在");
        }
        audit.publish("TALENT_WORK_SHIFT_UPDATED", "UPDATE", "talent_work_shift", id, "LOW");
        return toShiftView(requireShift(tenantId, id));
    }

    @Transactional
    public void deleteShift(long id) {
        long tenantId = TalentContext.tenantId();
        requireShift(tenantId, id);
        scheduleMapper.deleteShift(tenantId, id, TalentContext.userId());
        audit.publish("TALENT_WORK_SHIFT_DELETED", "DELETE", "talent_work_shift", id, "LOW");
    }

    // ---------- 规则 ----------

    @Transactional(readOnly = true)
    public List<AttendanceRuleView> rules(String status) {
        return scheduleMapper.listRules(TalentContext.tenantId(), blankToNull(status))
                .stream().map(this::toRuleView).toList();
    }

    @Transactional
    public AttendanceRuleView createRule(AttendanceRuleRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        String code = requireText(request == null ? null : request.code(), "规则编码不能为空");
        String name = requireText(request.name(), "规则名称不能为空");
        int standard = positive(request.standardWorkMinutes(), 480, "标准工时必须大于 0");
        int makeupLimit = nonNegative(request.makeupLimitMonthly(), 3, "每月补卡上限不能为负");
        String policy = policyOrDefault(request.missingCardPolicy());
        checkEffectiveRange(request.effectiveFrom(), request.effectiveTo());
        long id = IdWorker.getId();
        try {
            scheduleMapper.insertRule(id, tenantId, code, name, standard,
                    nonNegative(request.lateGraceMinutes(), 0, "迟到宽限不能为负"),
                    nonNegative(request.earlyGraceMinutes(), 0, "早退宽限不能为负"), policy, makeupLimit,
                    request.effectiveFrom(), request.effectiveTo(),
                    statusOrDefault(request.status(), SHIFT_STATUSES, "规则状态必须为 ACTIVE/INACTIVE"), userId);
        } catch (DuplicateKeyException ex) {
            throw new BizException(TalentErrorCode.ATTENDANCE_RULE_INVALID, "规则编码已存在");
        }
        audit.publish("TALENT_ATTENDANCE_RULE_CREATED", "CREATE", "talent_attendance_rule", id, "LOW");
        return toRuleView(requireRule(tenantId, id));
    }

    @Transactional
    public AttendanceRuleView updateRule(long id, AttendanceRuleRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        Map<String, Object> current = requireRule(tenantId, id);
        String code = requireText(request == null ? null : request.code(), "规则编码不能为空");
        String name = requireText(request.name(), "规则名称不能为空");
        Integer version = request.version() == null ? Rows.intg(current, "version") : request.version();
        checkEffectiveRange(request.effectiveFrom(), request.effectiveTo());
        try {
            int updated = scheduleMapper.updateRule(tenantId, id, code, name,
                    positive(request.standardWorkMinutes(), 480, "标准工时必须大于 0"),
                    nonNegative(request.lateGraceMinutes(), 0, "迟到宽限不能为负"),
                    nonNegative(request.earlyGraceMinutes(), 0, "早退宽限不能为负"),
                    policyOrDefault(request.missingCardPolicy()),
                    nonNegative(request.makeupLimitMonthly(), 3, "每月补卡上限不能为负"),
                    request.effectiveFrom(), request.effectiveTo(),
                    statusOrDefault(request.status(), SHIFT_STATUSES, "规则状态必须为 ACTIVE/INACTIVE"),
                    userId, version);
            if (updated == 0) {
                throw new BizException(TalentErrorCode.STATE_CONFLICT, "规则已被修改，请刷新后重试");
            }
        } catch (DuplicateKeyException ex) {
            throw new BizException(TalentErrorCode.ATTENDANCE_RULE_INVALID, "规则编码已存在");
        }
        audit.publish("TALENT_ATTENDANCE_RULE_UPDATED", "UPDATE", "talent_attendance_rule", id, "LOW");
        return toRuleView(requireRule(tenantId, id));
    }

    @Transactional
    public void deleteRule(long id) {
        long tenantId = TalentContext.tenantId();
        requireRule(tenantId, id);
        scheduleMapper.deleteRule(tenantId, id, TalentContext.userId());
        audit.publish("TALENT_ATTENDANCE_RULE_DELETED", "DELETE", "talent_attendance_rule", id, "LOW");
    }

    // ---------- 排班 ----------

    @Transactional(readOnly = true)
    public List<ShiftAssignmentView> schedules(Long employeeId, LocalDate from, LocalDate to) {
        return scheduleMapper.listAssignments(TalentContext.tenantId(), employeeId, from, to)
                .stream().map(this::toAssignmentView).toList();
    }

    /** 员工自助排班：只按登录账号绑定的员工查询，不接受外部传入 employeeId。 */
    @Transactional(readOnly = true)
    public List<ShiftAssignmentView> mySchedules(LocalDate from, LocalDate to) {
        Long employeeId = employeeBindingService.currentEmployeeIdOrNull();
        if (employeeId == null) {
            return List.of();
        }
        return schedules(employeeId, from, to);
    }

    @Transactional
    public ShiftAssignmentView createSchedule(ShiftAssignmentRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        long employeeId = requireEmployeeId(tenantId, request == null ? null : request.employeeId());
        long shiftId = requireShiftId(tenantId, request.shiftId());
        LocalDate scheduleDate = request.scheduleDate() == null
                ? LocalDate.now() : request.scheduleDate();
        String status = statusOrDefault(request.status(), SCHEDULE_STATUSES, "PLANNED",
                "排班状态必须为 PLANNED/CANCELED");
        long id = IdWorker.getId();
        try {
            scheduleMapper.insertAssignment(id, tenantId, employeeId, shiftId, scheduleDate, request.deptId(),
                    status, trimToNull(request.remark()), userId);
        } catch (DuplicateKeyException ex) {
            throw new BizException(TalentErrorCode.ATTENDANCE_SCHEDULE_INVALID, "该员工当日已存在排班");
        }
        audit.publish("TALENT_SHIFT_ASSIGNED", "CREATE", "talent_shift_assignment", id, "LOW");
        return toAssignmentView(requireAssignment(tenantId, id));
    }

    @Transactional
    public ShiftAssignmentView updateSchedule(long id, ShiftAssignmentRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        Map<String, Object> current = requireAssignment(tenantId, id);
        long shiftId = requireShiftId(tenantId, request == null ? null : request.shiftId());
        LocalDate scheduleDate = request.scheduleDate() != null
                ? request.scheduleDate() : Rows.date(current, "scheduleDate");
        Integer version = request.version() == null ? Rows.intg(current, "version") : request.version();
        try {
            int updated = scheduleMapper.updateAssignment(tenantId, id, shiftId, scheduleDate,
                    request.deptId(), statusOrDefault(request.status(), SCHEDULE_STATUSES, "PLANNED",
                            "排班状态必须为 PLANNED/CANCELED"), trimToNull(request.remark()),
                    userId, version);
            if (updated == 0) {
                throw new BizException(TalentErrorCode.STATE_CONFLICT, "排班已被修改，请刷新后重试");
            }
        } catch (DuplicateKeyException ex) {
            throw new BizException(TalentErrorCode.ATTENDANCE_SCHEDULE_INVALID, "该员工当日已存在排班");
        }
        audit.publish("TALENT_SHIFT_ASSIGNMENT_UPDATED", "UPDATE", "talent_shift_assignment", id, "LOW");
        return toAssignmentView(requireAssignment(tenantId, id));
    }

    @Transactional
    public void deleteSchedule(long id) {
        long tenantId = TalentContext.tenantId();
        requireAssignment(tenantId, id);
        scheduleMapper.deleteAssignment(tenantId, id, TalentContext.userId());
        audit.publish("TALENT_SHIFT_ASSIGNMENT_DELETED", "DELETE", "talent_shift_assignment", id, "LOW");
    }

    // ---------- 打卡解析 ----------

    /**
     * 解析某员工某日的排班与规则：排班优先，未排班时只返回规则（时间由调用方回退默认作息）。
     */
    @Transactional(readOnly = true)
    public ShiftPlan resolvePlan(long tenantId, long employeeId, LocalDate date) {
        Map<String, Object> rule = scheduleMapper.findEffectiveRule(tenantId, date);
        String policy = rule == null ? "EXCEPTION" : Rows.str(rule, "missingCardPolicy");
        int makeupLimit = rule == null ? 3 : Rows.intVal(rule, "makeupLimitMonthly");
        int ruleLateGrace = rule == null ? 0 : Rows.intVal(rule, "lateGraceMinutes");
        int ruleEarlyGrace = rule == null ? 0 : Rows.intVal(rule, "earlyGraceMinutes");
        Long ruleId = rule == null ? null : Rows.lng(rule, "id");

        Map<String, Object> assignment = scheduleMapper.findByEmployeeAndDate(tenantId, employeeId, date);
        if (assignment == null || !"PLANNED".equals(Rows.str(assignment, "status"))) {
            return new ShiftPlan(null, ruleId, null, null, false, 0,
                    ruleLateGrace, ruleEarlyGrace, policy, makeupLimit);
        }
        long shiftId = Rows.lngVal(assignment, "shiftId");
        Map<String, Object> shift = scheduleMapper.findShift(tenantId, shiftId);
        if (shift == null || !"ACTIVE".equals(Rows.str(shift, "status"))) {
            return new ShiftPlan(null, ruleId, null, null, false, 0,
                    ruleLateGrace, ruleEarlyGrace, policy, makeupLimit);
        }
        return new ShiftPlan(shiftId, ruleId,
                LocalTime.parse(Rows.str(shift, "workStart")),
                LocalTime.parse(Rows.str(shift, "workEnd")),
                Rows.intVal(shift, "crossDay") != 0,
                Rows.intVal(shift, "breakMinutes"),
                Rows.intVal(shift, "lateGraceMinutes"),
                Rows.intVal(shift, "earlyGraceMinutes"),
                policy, makeupLimit);
    }

    // ---------- 视图与校验 ----------

    private WorkShiftView toShiftView(Map<String, Object> row) {
        return new WorkShiftView(Rows.lngVal(row, "id"), Rows.str(row, "code"), Rows.str(row, "name"),
                Rows.str(row, "workStart"), Rows.str(row, "workEnd"), Rows.intVal(row, "crossDay") != 0,
                Rows.intVal(row, "breakMinutes"), Rows.intVal(row, "lateGraceMinutes"),
                Rows.intVal(row, "earlyGraceMinutes"), Rows.str(row, "status"), Rows.intg(row, "version"));
    }

    private AttendanceRuleView toRuleView(Map<String, Object> row) {
        return new AttendanceRuleView(Rows.lngVal(row, "id"), Rows.str(row, "code"), Rows.str(row, "name"),
                Rows.intVal(row, "standardWorkMinutes"), Rows.intVal(row, "lateGraceMinutes"),
                Rows.intVal(row, "earlyGraceMinutes"), Rows.str(row, "missingCardPolicy"),
                Rows.intVal(row, "makeupLimitMonthly"), Rows.date(row, "effectiveFrom"),
                Rows.date(row, "effectiveTo"), Rows.str(row, "status"), Rows.intg(row, "version"));
    }

    private ShiftAssignmentView toAssignmentView(Map<String, Object> row) {
        return new ShiftAssignmentView(Rows.lngVal(row, "id"), Rows.lngVal(row, "employeeId"),
                Rows.str(row, "employeeName"), Rows.lng(row, "shiftId"), Rows.str(row, "shiftCode"),
                Rows.str(row, "shiftName"), Rows.date(row, "scheduleDate"), Rows.lng(row, "deptId"),
                Rows.str(row, "status"), Rows.str(row, "remark"), Rows.intg(row, "version"));
    }

    private Map<String, Object> requireShift(long tenantId, long id) {
        Map<String, Object> row = scheduleMapper.findShift(tenantId, id);
        if (row == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "班次不存在");
        }
        return row;
    }

    private Map<String, Object> requireRule(long tenantId, long id) {
        Map<String, Object> row = scheduleMapper.findRule(tenantId, id);
        if (row == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "考勤规则不存在");
        }
        return row;
    }

    private Map<String, Object> requireAssignment(long tenantId, long id) {
        Map<String, Object> row = scheduleMapper.findAssignment(tenantId, id);
        if (row == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "排班计划不存在");
        }
        return row;
    }

    private long requireEmployeeId(long tenantId, Long employeeId) {
        if (employeeId == null) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "员工不能为空");
        }
        if (employeeMapper.findEmployee(tenantId, employeeId) == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "员工不存在");
        }
        return employeeId;
    }

    private long requireShiftId(long tenantId, Long shiftId) {
        if (shiftId == null) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "班次不能为空");
        }
        Map<String, Object> shift = requireShift(tenantId, shiftId);
        if (!"ACTIVE".equals(Rows.str(shift, "status"))) {
            throw new BizException(TalentErrorCode.ATTENDANCE_SCHEDULE_INVALID, "停用班次不可用于排班");
        }
        return shiftId;
    }

    private String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, message);
        }
        return value.trim();
    }

    private LocalTime parseTime(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, message);
        }
        try {
            return LocalTime.parse(value.trim());
        } catch (RuntimeException ex) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, message);
        }
    }

    private int nonNegative(Integer value, int fallback, String message) {
        int resolved = value == null ? fallback : value;
        if (resolved < 0) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, message);
        }
        return resolved;
    }

    private int positive(Integer value, int fallback, String message) {
        int resolved = value == null ? fallback : value;
        if (resolved <= 0) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, message);
        }
        return resolved;
    }

    private String statusOrDefault(String value, Set<String> allowed, String message) {
        return statusOrDefault(value, allowed, "ACTIVE", message);
    }

    private String statusOrDefault(String value, Set<String> allowed, String fallback, String message) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String status = value.trim().toUpperCase();
        if (!allowed.contains(status)) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, message);
        }
        return status;
    }

    private String policyOrDefault(String value) {
        if (value == null || value.isBlank()) {
            return "EXCEPTION";
        }
        String policy = value.trim().toUpperCase();
        if (!MISSING_POLICIES.contains(policy)) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "缺卡策略必须为 EXCEPTION/ABSENT");
        }
        return policy;
    }

    private void checkEffectiveRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "规则失效日期不能早于生效日期");
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
