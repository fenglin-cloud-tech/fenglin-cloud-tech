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

    public record Shift(String id, String code, String name, String startTime, String endTime,
                        int breakMinutes, int flexMinutes, int lateGraceMinutes,
                        int earlyGraceMinutes, String status, double workHours) {
    }

    public record ShiftRequest(String id, @NotBlank String code, @NotBlank String name, String startTime,
                               String endTime, Integer breakMinutes, Integer flexMinutes, Integer lateGraceMinutes,
                               Integer earlyGraceMinutes, String status) {
    }

    public record Template(String id, String code, String name, String shiftId, String shiftName,
                           String workdays) {
    }

    public record Schedule(String id, String employeeId, String employeeName, String departmentId,
                           String departmentName, String date, String shiftId, String shiftName,
                           String shiftStart, String shiftEnd, String source) {
    }

    public record ScheduleRequest(String employeeId, String departmentId, @NotBlank String shiftId,
                                  String templateId, String startDate, String endDate,
                                  List<Integer> workdays, String source) {
    }

    public record ClockRequest(String employeeId, @NotBlank String clockType, String clockTime, String source,
                               String ip, String wifiSsid, BigDecimal latitude, BigDecimal longitude,
                               String location, String locationSource, String device,
                               String idempotencyKey, String remark) {
    }

    public record ClockRecord(String id, String employeeId, String employeeName, String workDate,
                              String clockType, String clockTime, String source, String status,
                              int lateMinutes, int earlyMinutes, String ip, String wifiSsid,
                              BigDecimal latitude, BigDecimal longitude, String location,
                              String locationSource, String remark, String createdAt) {
    }

    public record ClockResult(ClockRecord record, boolean duplicate, String message) {
    }

    public record TodayEmployee(String id, String employeeNo, String name, String departmentName) {
    }

    public record TodayShift(String id, String name, String startTime, String endTime,
                             int breakMinutes) {
    }

    public record TodayLeave(String leaveTypeName, String startDate, String endDate,
                             BigDecimal days) {
    }

    public record Today(String date, TodayEmployee employee, TodayShift shift, String scheduleSource,
                        List<ClockRecord> clocks, String status, int lateMinutes, int earlyMinutes,
                        int openExceptions, TodayLeave leave) {
    }

    public record RecordPage(List<ClockRecord> items, int total) {
    }

    public record CalendarDay(String date, String shiftId, String shiftName, String shiftStart,
                              String shiftEnd, String status, String inTime, String outTime,
                              int lateMinutes, int earlyMinutes, int breakMinutes,
                              String leaveTypeName, BigDecimal overtimeHours) {
    }

    public record Calendar(String month, String employeeId, List<CalendarDay> items) {
    }

    public record LeaveType(String id, String code, String name, boolean paid,
                            BigDecimal annualQuota, String unit, boolean requiresBalance) {
    }

    public record LeaveBalance(String leaveTypeId, String leaveTypeName, int year,
                               BigDecimal grantedDays, BigDecimal usedDays,
                               BigDecimal remainingDays) {
    }

    public record LeaveRequestView(String id, String employeeId, String employeeName,
                                   String leaveTypeId, String leaveTypeCode, String leaveTypeName,
                                   String startDate, String endDate, BigDecimal days, String reason,
                                   String status, String approverEmployeeId, String approverName,
                                   String approverSource, String approvedAt, String comment,
                                   String createdAt) {
    }

    public record ApplyLeaveRequest(String employeeId, String leaveTypeId, String startDate,
                                    String endDate, String reason) {
    }

    public record OvertimeView(String id, String employeeId, String employeeName,
                               String overtimeDate, String startTime, String endTime,
                               BigDecimal hours, String type, String reason, String status,
                               BigDecimal compTimeDays, String approverEmployeeId,
                               String approverName, String approverSource, String approvedAt,
                               String comment, String createdAt) {
    }

    public record ApplyOvertimeRequest(String employeeId, String overtimeDate, String startTime,
                                       String endTime, @NotBlank String type, String reason,
                                       Boolean compTime) {
    }

    public record ExceptionView(String id, String employeeId, String employeeName, String workDate,
                                String type, String typeLabel, String detail, String status,
                                String appealReason, String appealedAt, String resolvedBy,
                                String resolvedAt, String resolution, String createdAt) {
    }

    public record AppealRequest(String reason) {
    }

    public record ApprovalRequest(String comment, String reason) {
    }

    public record ResolveRequest(String resolution, Boolean accepted) {
    }

    public record SummaryRow(String employeeId, String employeeNo, String employeeName,
                             String departmentName, int workDays, int presentDays, int lateCount,
                             int earlyCount, BigDecimal absentDays, BigDecimal leaveDays,
                             BigDecimal overtimeHours, String status) {
    }

    public record SummaryTotals(int employeeCount, int workDays, int presentDays, int lateCount,
                                int earlyCount, BigDecimal absentDays, BigDecimal leaveDays,
                                BigDecimal overtimeHours) {
    }

    public record Summary(String month, String status, String closedAt, String closedBy,
                          List<SummaryRow> employees, SummaryTotals totals) {
    }

    public record CloseResult(String month, String status, int employeeCount,
                              SummaryTotals totals, String closedAt, String closedBy,
                              String comment) {
    }

    public record TeamRow(String employeeId, String employeeNo, String employeeName,
                          String departmentName, String shiftId, String shiftName,
                          String shiftStart, String shiftEnd, String inTime, String outTime,
                          String status, int lateMinutes, int earlyMinutes, String leaveTypeName) {
    }

    public record Team(String date, List<TeamRow> items) {
    }

    public record Option(String code, String label) {
    }

    public record AttMeta(List<Shift> shifts, List<Template> templates,
                          List<LeaveType> leaveTypes, List<LeaveBalance> leaveBalances,
                          List<Option> clockSources, List<Option> exceptionTypes,
                          List<Option> leaveStatuses, List<Option> overtimeTypes,
                          List<Option> scheduleSources) {
    }
}
