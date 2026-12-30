package com.fenglin.cloud.pay.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.pay.dao.PayRepository;
import com.fenglin.cloud.pay.dao.PayRepository.AttendanceRow;
import com.fenglin.cloud.pay.dto.PayDtos.AttendanceSyncResult;

/**
 * 考勤月结快照：把 HCM 月结口径落到薪酬域，算薪时只读快照，保证同批次重复算薪结果一致。
 */
@Service
public class PayAttendanceService {

    private static final String SNAPSHOT_COLUMNS = """
            employee_id, work_days, present_days, absent_days, leave_days, unpaid_leave_days,
            overtime_hours, month_closed
            """;

    private final JdbcTemplate jdbc;
    private final PayAttendanceClient attendanceClient;

    public PayAttendanceService(JdbcTemplate jdbc, PayAttendanceClient attendanceClient) {
        this.jdbc = jdbc;
        this.attendanceClient = attendanceClient;
    }

    /**
     * 同步相关数据，入参依次为业务期间。
     *
     * @param month 业务期间
     *
     * @return 相关数据
     */
    @Transactional
    public AttendanceSyncResult sync(String month) {
        String tenantId = PaySupport.requireTenant();
        YearMonth period = PaySupport.month(month, "月份");
        PayAttendanceClient.AttendanceMonth attendance =
                attendanceClient.fetch(tenantId, period.toString());
        Timestamp now = Timestamp.from(Instant.now());
        for (AttendanceRow row : attendance.rows()) {
            jdbc.update("""
                    DELETE FROM pay_attendance_snapshot
                    WHERE tenant_id = ? AND employee_id = ? AND period_no = ?
                    """, tenantId, row.employeeId(), period.toString());
            jdbc.update("""
                    INSERT INTO pay_attendance_snapshot (tenant_id, employee_id, period_no,
                        work_days, present_days, absent_days, leave_days, unpaid_leave_days,
                        overtime_hours, month_closed, synced_at, synced_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, tenantId, row.employeeId(), period.toString(), row.workDays(),
                    row.presentDays(), row.absentDays(), row.leaveDays(), row.unpaidLeaveDays(),
                    row.overtimeHours(), attendance.closed(), now, PaySupport.operatorName());
        }
        return new AttendanceSyncResult(period.toString(), attendance.rows().size(),
                attendance.closed(), PaySupport.iso(now));
    }

    Map<String, AttendanceRow> snapshots(String tenantId, String periodNo) {
        Map<String, AttendanceRow> rows = new LinkedHashMap<>();
        List<AttendanceRow> items = jdbc.query("SELECT " + SNAPSHOT_COLUMNS
                        + " FROM pay_attendance_snapshot WHERE tenant_id = ? AND period_no = ?",
                PayRepository.ATTENDANCE_MAPPER, tenantId, periodNo);
        for (AttendanceRow row : items) {
            rows.put(row.employeeId(), row);
        }
        return rows;
    }

    boolean monthClosed(Map<String, AttendanceRow> snapshots) {
        if (snapshots.isEmpty()) {
            return false;
        }
        return snapshots.values().stream().allMatch(AttendanceRow::monthClosed);
    }
}
