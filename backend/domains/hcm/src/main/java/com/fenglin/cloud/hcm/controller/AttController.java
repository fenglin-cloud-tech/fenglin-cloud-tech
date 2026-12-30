package com.fenglin.cloud.hcm.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.hcm.dto.AttDtos.AppealRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.ApplyLeaveRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.ApplyOvertimeRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.ApprovalRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.AttMeta;
import com.fenglin.cloud.hcm.dto.AttDtos.Calendar;
import com.fenglin.cloud.hcm.dto.AttDtos.ClockRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.ClockResult;
import com.fenglin.cloud.hcm.dto.AttDtos.CloseResult;
import com.fenglin.cloud.hcm.dto.AttDtos.ExceptionView;
import com.fenglin.cloud.hcm.dto.AttDtos.LeaveRequestView;
import com.fenglin.cloud.hcm.dto.AttDtos.Option;
import com.fenglin.cloud.hcm.dto.AttDtos.OvertimeView;
import com.fenglin.cloud.hcm.dto.AttDtos.RecordPage;
import com.fenglin.cloud.hcm.dto.AttDtos.ResolveRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.Schedule;
import com.fenglin.cloud.hcm.dto.AttDtos.ScheduleRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.Shift;
import com.fenglin.cloud.hcm.dto.AttDtos.ShiftRequest;
import com.fenglin.cloud.hcm.dto.AttDtos.Summary;
import com.fenglin.cloud.hcm.dto.AttDtos.Team;
import com.fenglin.cloud.hcm.dto.AttDtos.Today;
import com.fenglin.cloud.hcm.service.AttAttendanceService;
import com.fenglin.cloud.hcm.service.AttLeaveService;
import com.fenglin.cloud.hcm.service.AttScheduleService;
import com.fenglin.cloud.hcm.service.AttSummaryService;

/**
 * 丰麟云人力·考勤与排班对外接口，契约见 ecosystem/contracts/openapi/hcm.yaml 的 attendance 部分。
 * 权限点：att:read / att:clock / att:schedule:write / att:leave:approve / att:summary:close。
 */
@Tag(name = "人力资本 · Att")
@RestController
@RequestMapping({"/api/v1/hcm/attendance", "/api/hcm/attendance"})
public class AttController {

    private final AttScheduleService scheduleService;
    private final AttAttendanceService attendanceService;
    private final AttLeaveService leaveService;
    private final AttSummaryService summaryService;

    public AttController(AttScheduleService scheduleService,
                         AttAttendanceService attendanceService,
                         AttLeaveService leaveService, AttSummaryService summaryService) {
        this.scheduleService = scheduleService;
        this.attendanceService = attendanceService;
        this.leaveService = leaveService;
        this.summaryService = summaryService;
    }

    // ---------------------------------------------------------------- 打卡

    /**
     * 处理相关数据，入参依次为员工标识。
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    @GetMapping("/today")
    @RequirePermission({"att:read"})
    public ApiResponse<Today> today(@RequestParam(required = false) String employeeId) {
        return ApiResponse.ok(attendanceService.today(employeeId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/clock")
    @RequirePermission({"att:clock"})
    public ApiResponse<ClockResult> clock(@Valid @RequestBody ClockRequest request) {
        return ApiResponse.ok(attendanceService.clock(request));
    }

    @GetMapping("/records")
    @RequirePermission({"att:read"})
    public ApiResponse<RecordPage> records(@RequestParam(required = false) String employeeId,
                                           @RequestParam(required = false) String from,
                                           @RequestParam(required = false) String to) {
        return ApiResponse.ok(attendanceService.records(employeeId, from, to));
    }

    @GetMapping("/calendar")
    @RequirePermission({"att:read"})
    public ApiResponse<Calendar> calendar(@RequestParam(required = false) String month,
                                          @RequestParam(required = false) String employeeId) {
        return ApiResponse.ok(attendanceService.calendar(month, employeeId));
    }

    // ---------------------------------------------------------------- 班次与排班

    @GetMapping("/shifts")
    @RequirePermission({"att:read"})
    public ApiResponse<List<Shift>> shifts() {
        return ApiResponse.ok(scheduleService.shifts());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/shifts")
    @RequirePermission({"att:schedule:write"})
    public ApiResponse<Shift> createShift(@Valid @RequestBody ShiftRequest request) {
        return ApiResponse.ok(scheduleService.createShift(request));
    }

    @PutMapping("/shifts/{shiftId}")
    @RequirePermission({"att:schedule:write"})
    public ApiResponse<Shift> updateShift(@PathVariable String shiftId,
                                          @Valid @RequestBody ShiftRequest request) {
        return ApiResponse.ok(scheduleService.updateShift(shiftId, request));
    }

    @GetMapping("/schedules")
    @RequirePermission({"att:read"})
    public ApiResponse<List<Schedule>> schedules(@RequestParam(required = false) String employeeId,
                                                 @RequestParam(required = false) String departmentId,
                                                 @RequestParam(required = false) String from,
                                                 @RequestParam(required = false) String to) {
        return ApiResponse.ok(scheduleService.schedules(employeeId, departmentId, from, to));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/schedules")
    @RequirePermission({"att:schedule:write"})
    public ApiResponse<List<Schedule>> createSchedules(@Valid @RequestBody ScheduleRequest request) {
        return ApiResponse.ok(scheduleService.createSchedules(request));
    }

    // ---------------------------------------------------------------- 请假

    @GetMapping("/leaves")
    @RequirePermission({"att:read"})
    public ApiResponse<List<LeaveRequestView>> leaves(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.ok(leaveService.leaves(status, employeeId, from, to));
    }

    /**
     * 提交相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/leaves")
    @RequirePermission({"att:clock"})
    public ApiResponse<LeaveRequestView> applyLeave(@Valid @RequestBody ApplyLeaveRequest request) {
        return ApiResponse.ok(leaveService.applyLeave(request));
    }

    @PostMapping("/leaves/{leaveId}/approve")
    @RequirePermission({"att:leave:approve"})
    public ApiResponse<LeaveRequestView> approveLeave(
            @PathVariable String leaveId,
            @Valid @RequestBody(required = false) ApprovalRequest request) {
        return ApiResponse.ok(leaveService.approveLeave(leaveId,
                request == null ? null : request.comment()));
    }

    @PostMapping("/leaves/{leaveId}/reject")
    @RequirePermission({"att:leave:approve"})
    public ApiResponse<LeaveRequestView> rejectLeave(
            @PathVariable String leaveId,
            @Valid @RequestBody(required = false) ApprovalRequest request) {
        return ApiResponse.ok(leaveService.rejectLeave(leaveId,
                request == null ? null : (request.reason() == null
                        ? request.comment() : request.reason())));
    }

    // ---------------------------------------------------------------- 加班

    @GetMapping("/overtimes")
    @RequirePermission({"att:read"})
    public ApiResponse<List<OvertimeView>> overtimes(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.ok(leaveService.overtimes(status, employeeId, from, to));
    }

    /**
     * 提交相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/overtimes")
    @RequirePermission({"att:clock"})
    public ApiResponse<OvertimeView> applyOvertime(@Valid @RequestBody ApplyOvertimeRequest request) {
        return ApiResponse.ok(leaveService.applyOvertime(request));
    }

    @PostMapping("/overtimes/{overtimeId}/approve")
    @RequirePermission({"att:leave:approve"})
    public ApiResponse<OvertimeView> approveOvertime(
            @PathVariable String overtimeId,
            @Valid @RequestBody(required = false) ApprovalRequest request) {
        return ApiResponse.ok(leaveService.approveOvertime(overtimeId,
                request == null ? null : request.comment()));
    }

    @PostMapping("/overtimes/{overtimeId}/reject")
    @RequirePermission({"att:leave:approve"})
    public ApiResponse<OvertimeView> rejectOvertime(
            @PathVariable String overtimeId,
            @Valid @RequestBody(required = false) ApprovalRequest request) {
        return ApiResponse.ok(leaveService.rejectOvertime(overtimeId,
                request == null ? null : (request.reason() == null
                        ? request.comment() : request.reason())));
    }

    // ---------------------------------------------------------------- 考勤异常

    @GetMapping("/exceptions")
    @RequirePermission({"att:read"})
    public ApiResponse<List<ExceptionView>> exceptions(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ApiResponse.ok(attendanceService.exceptions(status, employeeId, from, to));
    }

    @PostMapping("/exceptions/{exceptionId}/appeal")
    @RequirePermission({"att:clock"})
    public ApiResponse<ExceptionView> appeal(@PathVariable String exceptionId,
                                             @Valid @RequestBody AppealRequest request) {
        return ApiResponse.ok(attendanceService.appeal(exceptionId, request));
    }

    @PostMapping("/exceptions/{exceptionId}/resolve")
    @RequirePermission({"att:leave:approve"})
    public ApiResponse<ExceptionView> resolve(@PathVariable String exceptionId,
                                              @Valid @RequestBody ResolveRequest request) {
        return ApiResponse.ok(attendanceService.resolve(exceptionId, request));
    }

    // ---------------------------------------------------------------- 汇总与团队

    @GetMapping("/summary")
    @RequirePermission({"att:read"})
    public ApiResponse<Summary> summary(@RequestParam(required = false) String month,
                                        @RequestParam(required = false) String employeeId,
                                        @RequestParam(required = false) String departmentId) {
        return ApiResponse.ok(summaryService.summary(month, employeeId, departmentId));
    }

    @PostMapping("/summary/{month}/close")
    @RequirePermission({"att:summary:close"})
    public ApiResponse<CloseResult> closeSummary(@PathVariable String month,
                                                 @Valid @RequestBody(required = false)
                                                 ApprovalRequest request) {
        return ApiResponse.ok(summaryService.close(month,
                request == null ? null : request.comment()));
    }

    /**
     * 处理相关数据，入参依次为业务日期。
     *
     * @param date 业务日期
     *
     * @return 相关数据
     */
    @GetMapping("/team")
    @RequirePermission({"att:read"})
    public ApiResponse<Team> team(@RequestParam(required = false) String date) {
        return ApiResponse.ok(attendanceService.team(date));
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 处理元数据，入参依次为年度。
     *
     * @param year 年度
     *
     * @return 元数据
     */
    @GetMapping("/meta")
    @RequirePermission({"att:read"})
    public ApiResponse<AttMeta> meta(@RequestParam(required = false) String year) {
        return ApiResponse.ok(new AttMeta(scheduleService.shifts(), scheduleService.templates(),
                leaveService.leaveTypes(), leaveService.balances(year),
                List.of(new Option("WEB", "网页打卡"), new Option("MOBILE", "移动打卡")),
                List.of(new Option("LATE", "迟到"), new Option("EARLY_LEAVE", "早退"),
                        new Option("MISSING_CLOCK", "缺卡")),
                List.of(new Option("PENDING", "待审批"), new Option("APPROVED", "已通过"),
                        new Option("REJECTED", "已驳回"), new Option("CANCELLED", "已撤销")),
                List.of(new Option("WORKDAY", "工作日加班"), new Option("WEEKEND", "休息日加班"),
                        new Option("HOLIDAY", "法定节假日加班")),
                List.of(new Option("TEMPLATE", "模板排班"), new Option("MANUAL", "手工排班"),
                        new Option("DEPARTMENT", "部门排班"))));
    }
}
