package com.fenglin.talent.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.talent.service.AttendanceConfigService;
import com.fenglin.talent.service.AttendanceService;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceClockRequest;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceHandleRequest;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceRecordView;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceRuleRequest;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceRuleView;
import com.fenglin.talent.web.dto.TalentDtos.AttendanceSummaryView;
import com.fenglin.talent.web.dto.TalentDtos.ShiftAssignmentRequest;
import com.fenglin.talent.web.dto.TalentDtos.ShiftAssignmentView;
import com.fenglin.talent.web.dto.TalentDtos.WorkShiftRequest;
import com.fenglin.talent.web.dto.TalentDtos.WorkShiftView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 考勤接口：员工打卡 / 我的考勤、管理端记录、异常处理与月度统计。
 */
@RestController
@RequestMapping("/api/talent/v1/attendance")
public class TalentAttendanceController {

    private static final String ADMIN_LIST = "talent:admin:attendance:list";
    private static final String ADMIN_MANAGE = "talent:admin:attendance:manage";
    private static final String CLOCK = "talent:attendance:clock";
    private static final String VIEW = "talent:attendance:view";
    private static final String SELF_VIEW = "talent:self:attendance:view";

    private final AttendanceService attendanceService;
    private final AttendanceConfigService configService;

    public TalentAttendanceController(AttendanceService attendanceService, AttendanceConfigService configService) {
        this.attendanceService = attendanceService;
        this.configService = configService;
    }

    @PostMapping("/clock")
    public ApiResponse<AttendanceRecordView> clock(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody(required = false) AttendanceClockRequest request) {
        PermissionGuard.require(permissions, CLOCK);
        return ApiResponse.success(attendanceService.clock(request));
    }

    @GetMapping("/records")
    public ApiResponse<PageResult<AttendanceRecordView>> records(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "employeeId", required = false) Long employeeId,
            @RequestParam(value = "from", required = false) LocalDate from,
            @RequestParam(value = "to", required = false) LocalDate to,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.require(permissions, ADMIN_LIST);
        return ApiResponse.success(attendanceService.list(employeeId, from, to, status, page, size));
    }

    @GetMapping("/exceptions")
    public ApiResponse<PageResult<AttendanceRecordView>> exceptions(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "from", required = false) LocalDate from,
            @RequestParam(value = "to", required = false) LocalDate to,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.require(permissions, ADMIN_LIST);
        return ApiResponse.success(attendanceService.exceptions(from, to, page, size));
    }

    @PostMapping("/records/{id}/handle")
    public ApiResponse<AttendanceRecordView> handle(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody AttendanceHandleRequest request) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        return ApiResponse.success(attendanceService.handle(id, request));
    }

    @GetMapping("/summary")
    public ApiResponse<AttendanceSummaryView> summary(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "month", required = false) String month,
            @RequestParam(value = "employeeId", required = false) Long employeeId) {
        PermissionGuard.require(permissions, ADMIN_LIST);
        return ApiResponse.success(attendanceService.summary(employeeId, parseMonth(month)));
    }

    @GetMapping("/my/records")
    public ApiResponse<PageResult<AttendanceRecordView>> myRecords(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "from", required = false) LocalDate from,
            @RequestParam(value = "to", required = false) LocalDate to,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size) {
        PermissionGuard.requireAny(permissions, VIEW, SELF_VIEW);
        return ApiResponse.success(attendanceService.myRecords(from, to, status, page, size));
    }

    @GetMapping("/my")
    public ApiResponse<AttendanceSummaryView> my(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "month", required = false) String month) {
        PermissionGuard.requireAny(permissions, VIEW, SELF_VIEW);
        return ApiResponse.success(attendanceService.mySummary(parseMonth(month)));
    }

    // ---------- 班次 / 规则 / 排班 ----------

    @GetMapping("/shifts")
    public ApiResponse<List<WorkShiftView>> shifts(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword) {
        PermissionGuard.require(permissions, ADMIN_LIST);
        return ApiResponse.success(configService.shifts(status, keyword));
    }

    @PostMapping("/shifts")
    public ApiResponse<WorkShiftView> createShift(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody WorkShiftRequest request) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        return ApiResponse.success(configService.createShift(request));
    }

    @PutMapping("/shifts/{id}")
    public ApiResponse<WorkShiftView> updateShift(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody WorkShiftRequest request) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        return ApiResponse.success(configService.updateShift(id, request));
    }

    @DeleteMapping("/shifts/{id}")
    public ApiResponse<Void> deleteShift(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        configService.deleteShift(id);
        return ApiResponse.success();
    }

    @GetMapping("/rules")
    public ApiResponse<List<AttendanceRuleView>> rules(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "status", required = false) String status) {
        PermissionGuard.require(permissions, ADMIN_LIST);
        return ApiResponse.success(configService.rules(status));
    }

    @PostMapping("/rules")
    public ApiResponse<AttendanceRuleView> createRule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody AttendanceRuleRequest request) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        return ApiResponse.success(configService.createRule(request));
    }

    @PutMapping("/rules/{id}")
    public ApiResponse<AttendanceRuleView> updateRule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody AttendanceRuleRequest request) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        return ApiResponse.success(configService.updateRule(id, request));
    }

    @DeleteMapping("/rules/{id}")
    public ApiResponse<Void> deleteRule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        configService.deleteRule(id);
        return ApiResponse.success();
    }

    @GetMapping("/schedules")
    public ApiResponse<List<ShiftAssignmentView>> schedules(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "employeeId", required = false) Long employeeId,
            @RequestParam(value = "from", required = false) LocalDate from,
            @RequestParam(value = "to", required = false) LocalDate to) {
        PermissionGuard.require(permissions, ADMIN_LIST);
        return ApiResponse.success(configService.schedules(employeeId, from, to));
    }

    @PostMapping("/schedules")
    public ApiResponse<ShiftAssignmentView> createSchedule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestBody ShiftAssignmentRequest request) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        return ApiResponse.success(configService.createSchedule(request));
    }

    @PutMapping("/schedules/{id}")
    public ApiResponse<ShiftAssignmentView> updateSchedule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id, @RequestBody ShiftAssignmentRequest request) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        return ApiResponse.success(configService.updateSchedule(id, request));
    }

    @DeleteMapping("/schedules/{id}")
    public ApiResponse<Void> deleteSchedule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id) {
        PermissionGuard.require(permissions, ADMIN_MANAGE);
        configService.deleteSchedule(id);
        return ApiResponse.success();
    }

    @GetMapping("/my/schedule")
    public ApiResponse<List<ShiftAssignmentView>> mySchedule(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(value = "from", required = false) LocalDate from,
            @RequestParam(value = "to", required = false) LocalDate to) {
        PermissionGuard.requireAny(permissions, VIEW, SELF_VIEW);
        return ApiResponse.success(configService.mySchedules(from, to));
    }

    private YearMonth parseMonth(String month) {
        return month == null || month.isBlank() ? YearMonth.now() : YearMonth.parse(month.trim());
    }
}
