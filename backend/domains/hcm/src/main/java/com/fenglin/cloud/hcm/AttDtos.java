package com.fenglin.cloud.hcm;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 考勤与排班接口出参/入参：与 ecosystem/contracts/openapi/hcm.yaml 的考勤 schema 一一对应。
 */
public final class AttDtos {

    private AttDtos() {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Shift(String id, String code, String name, String startTime, String endTime,
                        int breakMinutes, int flexMinutes, int lateGraceMinutes,
                        int earlyGraceMinutes, String status, double workHours) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ShiftRequest(String id, @NotBlank String code, @NotBlank String name, String startTime,
                               String endTime, Integer breakMinutes, Integer flexMinutes, Integer lateGraceMinutes,
                               Integer earlyGraceMinutes, String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Template(String id, String code, String name, String shiftId, String shiftName,
                           String workdays) {
    }

    /**
     * 排班记录，作为人力资源域内部传递的数据载体。
     */
    public record Schedule(String id, String employeeId, String employeeName, String departmentId,
                           String departmentName, String date, String shiftId, String shiftName,
                           String shiftStart, String shiftEnd, String source) {
    }

    /**
     * 排班请求体，字段与契约 schema 一一对应。
     */
    public record ScheduleRequest(String employeeId, String departmentId, @NotBlank String shiftId,
                                  String templateId, String startDate, String endDate,
                                  List<Integer> workdays, String source) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ClockRequest(String employeeId, @NotBlank String clockType, String clockTime, String source,
                               String ip, String wifiSsid, BigDecimal latitude, BigDecimal longitude,
                               String location, String locationSource, String device,
                               String idempotencyKey, String remark) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ClockRecord(String id, String employeeId, String employeeName, String workDate,
                              String clockType, String clockTime, String source, String status,
                              int lateMinutes, int earlyMinutes, String ip, String wifiSsid,
                              BigDecimal latitude, BigDecimal longitude, String location,
                              String locationSource, String remark, String createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ClockResult(ClockRecord record, boolean duplicate, String message) {
    }

    /**
     * 员工记录，作为人力资源域内部传递的数据载体。
     */
    public record TodayEmployee(String id, String employeeNo, String name, String departmentName) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record TodayShift(String id, String name, String startTime, String endTime,
                             int breakMinutes) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record TodayLeave(String leaveTypeName, String startDate, String endDate,
                             BigDecimal days) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Today(String date, TodayEmployee employee, TodayShift shift, String scheduleSource,
                        List<ClockRecord> clocks, String status, int lateMinutes, int earlyMinutes,
                        int openExceptions, TodayLeave leave) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record RecordPage(List<ClockRecord> items, int total) {
    }

    /**
     * 日历记录，作为人力资源域内部传递的数据载体。
     */
    public record CalendarDay(String date, String shiftId, String shiftName, String shiftStart,
                              String shiftEnd, String status, String inTime, String outTime,
                              int lateMinutes, int earlyMinutes, int breakMinutes,
                              String leaveTypeName, BigDecimal overtimeHours) {
    }

    /**
     * 日历记录，作为人力资源域内部传递的数据载体。
     */
    public record Calendar(String month, String employeeId, List<CalendarDay> items) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record LeaveType(String id, String code, String name, boolean paid,
                            BigDecimal annualQuota, String unit, boolean requiresBalance) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record LeaveBalance(String leaveTypeId, String leaveTypeName, int year,
                               BigDecimal grantedDays, BigDecimal usedDays,
                               BigDecimal remainingDays) {
    }

    /**
     * 人力资源视图对象，仅承载对外展示字段。
     */
    public record LeaveRequestView(String id, String employeeId, String employeeName,
                                   String leaveTypeId, String leaveTypeCode, String leaveTypeName,
                                   String startDate, String endDate, BigDecimal days, String reason,
                                   String status, String approverEmployeeId, String approverName,
                                   String approverSource, String approvedAt, String comment,
                                   String createdAt) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ApplyLeaveRequest(String employeeId, String leaveTypeId, String startDate,
                                    String endDate, String reason) {
    }

    /**
     * 人力资源视图对象，仅承载对外展示字段。
     */
    public record OvertimeView(String id, String employeeId, String employeeName,
                               String overtimeDate, String startTime, String endTime,
                               BigDecimal hours, String type, String reason, String status,
                               BigDecimal compTimeDays, String approverEmployeeId,
                               String approverName, String approverSource, String approvedAt,
                               String comment, String createdAt) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ApplyOvertimeRequest(String employeeId, String overtimeDate, String startTime,
                                       String endTime, @NotBlank String type, String reason,
                                       Boolean compTime) {
    }

    /**
     * 人力资源视图对象，仅承载对外展示字段。
     */
    public record ExceptionView(String id, String employeeId, String employeeName, String workDate,
                                String type, String typeLabel, String detail, String status,
                                String appealReason, String appealedAt, String resolvedBy,
                                String resolvedAt, String resolution, String createdAt) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record AppealRequest(String reason) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ApprovalRequest(String comment, String reason) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ResolveRequest(String resolution, Boolean accepted) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record SummaryRow(String employeeId, String employeeNo, String employeeName,
                             String departmentName, int workDays, int presentDays, int lateCount,
                             int earlyCount, BigDecimal absentDays, BigDecimal leaveDays,
                             BigDecimal overtimeHours, String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record SummaryTotals(int employeeCount, int workDays, int presentDays, int lateCount,
                                int earlyCount, BigDecimal absentDays, BigDecimal leaveDays,
                                BigDecimal overtimeHours) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Summary(String month, String status, String closedAt, String closedBy,
                          List<SummaryRow> employees, SummaryTotals totals) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record CloseResult(String month, String status, int employeeCount,
                              SummaryTotals totals, String closedAt, String closedBy,
                              String comment) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record TeamRow(String employeeId, String employeeNo, String employeeName,
                          String departmentName, String shiftId, String shiftName,
                          String shiftStart, String shiftEnd, String inTime, String outTime,
                          String status, int lateMinutes, int earlyMinutes, String leaveTypeName) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Team(String date, List<TeamRow> items) {
    }

    /**
     * 选项记录，作为人力资源域内部传递的数据载体。
     */
    public record Option(String code, String label) {
    }

    /**
     * 考勤元数据记录，作为人力资源域内部传递的数据载体。
     */
    public record AttMeta(List<Shift> shifts, List<Template> templates,
                          List<LeaveType> leaveTypes, List<LeaveBalance> leaveBalances,
                          List<Option> clockSources, List<Option> exceptionTypes,
                          List<Option> leaveStatuses, List<Option> overtimeTypes,
                          List<Option> scheduleSources) {
    }
}
