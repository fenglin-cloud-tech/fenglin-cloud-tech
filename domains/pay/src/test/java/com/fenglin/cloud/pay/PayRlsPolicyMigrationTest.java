package com.fenglin.cloud.pay;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 薪酬租户表 RLS 迁移契约：PostgreSQL 下全部业务表均启用并强制行级安全。
 */
class PayRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForPayTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__pay_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"pay_salary_item", "pay_salary_profile",
                "pay_social_config", "pay_special_deduction", "pay_payroll_batch",
                "pay_payroll_item", "pay_tax_record", "pay_payslip", "pay_bank_file",
                "pay_approval", "pay_attendance_snapshot"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
