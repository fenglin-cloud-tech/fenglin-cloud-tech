package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 考勤与排班租户表 RLS 迁移契约：班次、排班、打卡、请假、加班、异常与月报均按租户隔离。
 */
class AttRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAttendanceTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V101__attendance_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"att_shift", "att_schedule_template", "att_schedule",
                "att_clock_record", "att_leave_type", "att_leave_balance", "att_leave_request",
                "att_overtime_request", "att_exception", "att_month_summary", "att_month_close"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
