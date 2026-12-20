package com.fenglin.cloud.pay;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Instant;

import static com.fenglin.cloud.pay.PayTestSupport.assertAmount;
import static com.fenglin.cloud.pay.PayTestSupport.calculate;
import static com.fenglin.cloud.pay.PayTestSupport.createBatch;
import static com.fenglin.cloud.pay.PayTestSupport.itemOf;
import static com.fenglin.cloud.pay.PayTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 考勤扣减：缺勤与无薪请假按日工资扣减，加班按小时工资 1.5 倍计发。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pay_att;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.pay.hcm.base-url="
})
@AutoConfigureMockMvc
class PayAttendanceDeductionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void deductsAbsenceAndUnpaidLeaveAndPaysOvertime() throws Exception {
        jdbc.update("""
                INSERT INTO pay_attendance_snapshot (tenant_id, employee_id, period_no, work_days,
                    present_days, absent_days, leave_days, unpaid_leave_days, overtime_hours,
                    month_closed, synced_at, synced_by)
                VALUES ('tnt_demo', 'emp_demo_001', '2026-11', 22, 20, 1.00, 1.00, 1.00, 8.00,
                        TRUE, ?, '考勤测试')
                """, Timestamp.from(Instant.now()));

        String batchId = createBatch(mockMvc, "2026-11").path("id").asText();
        JsonNode calculated = calculate(mockMvc, batchId);
        assertEquals(true, calculated.path("attendanceClosed").asBoolean());

        JsonNode items = read(mockMvc,
                get("/api/pay/payroll/batches/" + batchId + "/items"), null);
        JsonNode zhang = itemOf(items, "emp_demo_001");
        assertAmount("1.00", zhang.path("absentDays"));
        assertAmount("1.00", zhang.path("unpaidLeaveDays"));
        assertAmount("8.00", zhang.path("overtimeHours"));
        assertAmount("1931.03", zhang.path("overtimePay"));
        assertAmount("2574.71", zhang.path("attendanceDeduction"));
        assertAmount("32356.32", zhang.path("grossAmount"));
        assertAmount("20456.32", zhang.path("taxableIncome"));
        assertAmount("613.69", zhang.path("taxAmount"));
        assertAmount("26842.63", zhang.path("netAmount"));

        // 其他员工没有考勤快照，按零扣减计算
        JsonNode other = itemOf(items, "emp_demo_002");
        assertAmount("0.00", other.path("attendanceDeduction"));
        assertAmount("36500.00", other.path("grossAmount"));
    }
}
