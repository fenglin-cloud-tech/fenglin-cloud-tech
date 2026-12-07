package com.fenglin.talent.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.PageResult;
import com.fenglin.talent.TalentErrorCode;
import com.fenglin.talent.mapper.AttendanceMapper;
import com.fenglin.talent.service.AttendanceConfigService.ShiftPlan;
import com.fenglin.talent.support.Rows;
import com.fenglin.talent.support.TalentAudit;
import com.fenglin.talent.support.TalentContext;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceClockRequest;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceHandleRequest;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceRecordView;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceSummaryView;
import com.fenglin.talent.web.dto.TalentDtos.ShiftAssignmentView;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 考勤：一人一天一条日记录。打卡优先按当日排班与生效规则判定迟到/早退，未排班时回退租户默认作息。
 * 幂等由唯一索引 (tenant_id, employee_id, work_date) 兜底，重复打卡直接 409。
 */
@Service
public class AttendanceService {

    private static final Set<String> HANDLE_STATUSES = Set.of("NORMAL", "MAKEUP", "ABSENT", "MISSING");

    private final AttendanceMapper attendanceMapper;
    private final AttendanceConfigService configService;
    private final TalentAudit audit;
    private final EmployeeBindingService employeeBindingService;
    private final LocalTime defaultWorkStart;
    private final LocalTime defaultWorkEnd;

    public AttendanceService(AttendanceMapper attendanceMapper, AttendanceConfigService configService,
                             TalentAudit audit, EmployeeBindingService employeeBindingService,
                             @Value("${fenglin.talent.attendance.work-start:09:00}") String workStart,
                             @Value("${fenglin.talent.attendance.work-end:18:00}") String workEnd) {
        this.attendanceMapper = attendanceMapper;
        this.configService = configService;
        this.audit = audit;
        this.employeeBindingService = employeeBindingService;
        this.defaultWorkStart = LocalTime.parse(workStart);
        this.defaultWorkEnd = LocalTime.parse(workEnd);
    }

    @Transactional
    public AttendanceRecordView clock(AttendanceClockRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        long employeeId = employeeBindingService.requireCurrentEmployeeId();
        String type = request == null || request.clockType() == null ? "" : request.clockType().toUpperCase();
        if (!"IN".equals(type) && !"OUT".equals(type)) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "打卡类型必须为 IN 或 OUT");
        }
        LocalDate today = LocalDate.now();

        if ("IN".equals(type)) {
            Map<String, Object> existing = attendanceMapper.findDay(tenantId, employeeId, today);
            if (existing != null) {
                throw new BizException(TalentErrorCode.ATTENDANCE_CLOCK_CONFLICT, "今日已打卡上班");
            }
            // 上班前先结算此前未完成打卡的排班日，避免缺卡一直悬空。
            settleMissing(tenantId, employeeId, today.minusMonths(1), today.minusDays(1), userId);

            OffsetDateTime now = OffsetDateTime.now();
            ShiftPlan plan = configService.resolvePlan(tenantId, employeeId, today);
            OffsetDateTime scheduledStart = plan.scheduled()
                    ? OffsetDateTime.of(today.atTime(plan.start()), now.getOffset()) : null;
            OffsetDateTime scheduledEnd = plan.scheduled()
                    ? OffsetDateTime.of(endDate(today, plan).atTime(plan.end()), now.getOffset()) : null;
            LocalTime expectedStart = plan.scheduled() ? plan.start() : defaultWorkStart;
            OffsetDateTime expected = OffsetDateTime.of(today.atTime(expectedStart), now.getOffset());

            long lateDiff = Duration.between(expected, now).toMinutes();
            int lateMinutes = lateDiff > plan.lateGraceMinutes() ? (int) lateDiff : 0;
            String status = lateMinutes > 0 ? "LATE" : "NORMAL";
            String source = request.source() == null || request.source().isBlank() ? "WEB" : request.source();
            long id = IdWorker.getId();
            attendanceMapper.insertClockIn(id, tenantId, employeeId, today, now, source, status, lateMinutes,
                    plan.shiftId(), plan.ruleId(), scheduledStart, scheduledEnd, userId);
            audit.publish("TALENT_ATTENDANCE_CLOCKED_IN", "CREATE", "talent_attendance_record", id, "LOW");
            return toView(attendanceMapper.findById(tenantId, id));
        }

        // 下班卡：先找当日记录；跨天班次未下班时回落到昨日记录。
        Map<String, Object> existing = attendanceMapper.findDay(tenantId, employeeId, today);
        if (existing != null && Rows.instant(existing, "clockInAt") == null) {
            throw new BizException(TalentErrorCode.ATTENDANCE_CLOCK_CONFLICT, "缺少上班卡，请先打上班卡");
        }
        if (existing != null && Rows.instant(existing, "clockOutAt") != null) {
            throw new BizException(TalentErrorCode.ATTENDANCE_CLOCK_CONFLICT, "今日已打卡下班");
        }
        if (existing == null) {
            existing = findOpenCrossDayRecord(tenantId, employeeId, today.minusDays(1));
        }
        if (existing == null) {
            throw new BizException(TalentErrorCode.ATTENDANCE_CLOCK_CONFLICT, "缺少上班卡，请先打上班卡");
        }

        OffsetDateTime clockOutAt = OffsetDateTime.now();
        LocalDate workDate = Rows.date(existing, "workDate");
        ShiftPlan plan = configService.resolvePlan(tenantId, employeeId, workDate);
        Instant scheduledEndInstant = scheduledEndInstant(existing, workDate, plan, clockOutAt.getOffset());
        long earlyDiff = Duration.between(clockOutAt.toInstant(), scheduledEndInstant).toMinutes();
        int earlyMinutes = earlyDiff > plan.earlyGraceMinutes() ? (int) earlyDiff : 0;
        String previous = Rows.str(existing, "attStatus");
        boolean wasLate = "LATE".equals(previous) || "LATE_EARLY".equals(previous);
        String status = earlyMinutes > 0
                ? (wasLate ? "LATE_EARLY" : "EARLY")
                : (wasLate ? "LATE" : "NORMAL");
        Instant clockInInstant = Rows.instant(existing, "clockInAt");
        long rawMinutes = Duration.between(clockInInstant, clockOutAt.toInstant()).toMinutes();
        int workMinutes = (int) Math.max(rawMinutes - plan.breakMinutes(), 0);
        long id = Rows.lngVal(existing, "id");
        OffsetDateTime scheduledEnd = OffsetDateTime.ofInstant(scheduledEndInstant, clockOutAt.getOffset());
        attendanceMapper.updateClockOut(tenantId, id, clockOutAt, status, earlyMinutes, workMinutes,
                scheduledEnd, TalentContext.userId());
        audit.publish("TALENT_ATTENDANCE_CLOCKED_OUT", "UPDATE", "talent_attendance_record", id, "LOW");
        return toView(attendanceMapper.findById(tenantId, id));
    }

    @Transactional
    public PageResult<AttendanceRecordView> list(Long employeeId, LocalDate from, LocalDate to, String status,
                                                 Integer page, Integer size) {
        long tenantId = TalentContext.tenantId();
        int pageNo = TalentContext.page(page);
        int pageSize = TalentContext.size(size);
        if (from != null && to != null) {
            settleMissing(tenantId, employeeId, from, to, TalentContext.userId());
        }
        List<AttendanceRecordView> records = attendanceMapper
                .list(tenantId, employeeId, from, to, blankToNull(status), pageSize, (pageNo - 1) * pageSize)
                .stream().map(this::toView).toList();
        long total = attendanceMapper.count(tenantId, employeeId, from, to, blankToNull(status));
        return PageResult.of(records, total, pageNo, pageSize);
    }

    @Transactional
    public PageResult<AttendanceRecordView> exceptions(LocalDate from, LocalDate to, Integer page, Integer size) {
        long tenantId = TalentContext.tenantId();
        int pageNo = TalentContext.page(page);
        int pageSize = TalentContext.size(size);
        if (from != null && to != null) {
            settleMissing(tenantId, null, from, to, TalentContext.userId());
        }
        List<AttendanceRecordView> records = attendanceMapper
                .listExceptions(tenantId, from, to, pageSize, (pageNo - 1) * pageSize)
                .stream().map(this::toView).toList();
        return PageResult.of(records, attendanceMapper.countExceptions(tenantId, from, to), pageNo, pageSize);
    }

    @Transactional
    public AttendanceRecordView handle(long id, AttendanceHandleRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        if (request == null || request.status() == null || !HANDLE_STATUSES.contains(request.status())) {
            throw new BizException(TalentErrorCode.ATTENDANCE_HANDLE_INVALID,
                    "处理状态必须为 NORMAL/MAKEUP/ABSENT/MISSING");
        }
        Map<String, Object> current = attendanceMapper.findById(tenantId, id);
        if (current == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "考勤记录不存在");
        }
        if ("MAKEUP".equals(request.status())) {
            checkMakeupLimit(tenantId, id, current);
        }
        attendanceMapper.handleException(tenantId, id, request.status(), request.note(), userId);
        audit.publish("TALENT_ATTENDANCE_HANDLED", "UPDATE", "talent_attendance_record", id, "MEDIUM");
        return toView(attendanceMapper.findById(tenantId, id));
    }

    @Transactional
    public AttendanceSummaryView summary(Long employeeId, YearMonth month) {
        long tenantId = TalentContext.tenantId();
        settleMissing(tenantId, employeeId, month.atDay(1), month.atEndOfMonth(), TalentContext.userId());
        return toSummary(attendanceMapper.summary(tenantId, employeeId, month.atDay(1), month.atEndOfMonth()));
    }

    /**
     * 员工自助逐日明细：只按当前登录账号绑定的员工过滤，不接受外部传入 employeeId。
     */
    @Transactional
    public PageResult<AttendanceRecordView> myRecords(LocalDate from, LocalDate to, String status,
                                                      Integer page, Integer size) {
        Long employeeId = employeeBindingService.currentEmployeeIdOrNull();
        int pageNo = TalentContext.page(page);
        int pageSize = TalentContext.size(size);
        if (employeeId == null) {
            return PageResult.of(List.of(), 0, pageNo, pageSize);
        }
        return list(employeeId, from, to, status, pageNo, pageSize);
    }

    @Transactional
    public AttendanceSummaryView mySummary(YearMonth month) {
        Long employeeId = employeeBindingService.currentEmployeeIdOrNull();
        if (employeeId == null) {
            return toSummary(null);
        }
        return summary(employeeId, month);
    }

    /**
     * 缺卡结算：对已过去且存在排班的日期，补齐缺卡/缺勤记录；仅有单边打卡的记录标记为缺卡。
     * 已被人工处理（MAKEUP/ABSENT）或已补卡的不再覆盖。
     */
    private void settleMissing(long tenantId, Long employeeId, LocalDate from, LocalDate to, long userId) {
        if (from == null || to == null) {
            return;
        }
        LocalDate end = to.isAfter(LocalDate.now().minusDays(1)) ? LocalDate.now().minusDays(1) : to;
        if (end.isBefore(from)) {
            return;
        }
        List<ShiftAssignmentView> assignments = configService.schedules(employeeId, from, end).stream()
                .filter(item -> "PLANNED".equals(item.status()))
                .toList();
        for (ShiftAssignmentView assignment : assignments) {
            ShiftPlan plan = configService.resolvePlan(tenantId, assignment.employeeId(), assignment.scheduleDate());
            if (!plan.scheduled()) {
                continue;
            }
            boolean absentPolicy = "ABSENT".equals(plan.missingCardPolicy());
            String settleStatus = absentPolicy ? "ABSENT" : "MISSING";
            Map<String, Object> record = attendanceMapper.findDay(tenantId, assignment.employeeId(),
                    assignment.scheduleDate());
            if (record == null) {
                ZoneOffset offset = OffsetDateTime.now().getOffset();
                OffsetDateTime scheduledStart = OffsetDateTime.of(
                        assignment.scheduleDate().atTime(plan.start()), offset);
                OffsetDateTime scheduledEnd = OffsetDateTime.of(
                        endDate(assignment.scheduleDate(), plan).atTime(plan.end()), offset);
                long id = IdWorker.getId();
                attendanceMapper.insertSettled(id, tenantId, assignment.employeeId(), assignment.scheduleDate(),
                        settleStatus, plan.shiftId(), plan.ruleId(), scheduledStart, scheduledEnd, userId);
            } else {
                attendanceMapper.settleMissing(tenantId, Rows.lngVal(record, "id"), settleStatus, userId);
            }
        }
    }

    private Map<String, Object> findOpenCrossDayRecord(long tenantId, long employeeId, LocalDate date) {
        Map<String, Object> previous = attendanceMapper.findDay(tenantId, employeeId, date);
        if (previous == null) {
            return null;
        }
        Instant clockIn = Rows.instant(previous, "clockInAt");
        Instant clockOut = Rows.instant(previous, "clockOutAt");
        Instant scheduledEnd = Rows.instant(previous, "scheduledEnd");
        if (clockIn == null || clockOut != null || scheduledEnd == null) {
            return null;
        }
        return OffsetDateTime.now().toInstant().isBefore(scheduledEnd.plus(Duration.ofHours(12))) ? previous : null;
    }

    private Instant scheduledEndInstant(Map<String, Object> record, LocalDate workDate, ShiftPlan plan,
                                        ZoneOffset offset) {
        Instant stored = Rows.instant(record, "scheduledEnd");
        if (stored != null) {
            return stored;
        }
        LocalDate endDate = plan.scheduled() ? endDate(workDate, plan) : workDate;
        LocalTime endTime = plan.scheduled() ? plan.end() : defaultWorkEnd;
        return OffsetDateTime.of(endDate.atTime(endTime), offset).toInstant();
    }

    private LocalDate endDate(LocalDate workDate, ShiftPlan plan) {
        return plan.crossDay() ? workDate.plusDays(1) : workDate;
    }

    private void checkMakeupLimit(long tenantId, long recordId, Map<String, Object> current) {
        long employeeId = Rows.lngVal(current, "employeeId");
        LocalDate workDate = Rows.date(current, "workDate");
        ShiftPlan plan = configService.resolvePlan(tenantId, employeeId, workDate);
        YearMonth month = YearMonth.from(workDate);
        long used = attendanceMapper.countMakeup(tenantId, employeeId, recordId, month.atDay(1),
                month.atEndOfMonth());
        if (used >= plan.makeupLimitMonthly()) {
            throw new BizException(TalentErrorCode.ATTENDANCE_MAKEUP_LIMIT,
                    "本月补卡次数已达上限 " + plan.makeupLimitMonthly() + " 次");
        }
    }

    private AttendanceSummaryView toSummary(Map<String, Object> row) {
        if (row == null) {
            return new AttendanceSummaryView(0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
        return new AttendanceSummaryView(Rows.lngVal(row, "normalDays"), Rows.lngVal(row, "lateDays"),
                Rows.lngVal(row, "earlyDays"), Rows.lngVal(row, "lateEarlyDays"),
                Rows.lngVal(row, "missingDays"), Rows.lngVal(row, "absentDays"),
                Rows.lngVal(row, "workMinutes"), Rows.lngVal(row, "lateMinutes"),
                Rows.lngVal(row, "earlyMinutes"));
    }

    private AttendanceRecordView toView(Map<String, Object> row) {
        return new AttendanceRecordView(Rows.lngVal(row, "id"), Rows.lngVal(row, "employeeId"),
                Rows.date(row, "workDate"), Rows.instant(row, "clockInAt"), Rows.instant(row, "clockOutAt"),
                Rows.str(row, "source"), Rows.str(row, "attStatus"), Rows.intg(row, "workMinutes"),
                Rows.intg(row, "lateMinutes"), Rows.intg(row, "earlyMinutes"),
                Rows.str(row, "exceptionNote"), Rows.lng(row, "shiftId"), Rows.lng(row, "ruleId"),
                Rows.instant(row, "scheduledStart"), Rows.instant(row, "scheduledEnd"),
                Rows.intg(row, "version"));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
