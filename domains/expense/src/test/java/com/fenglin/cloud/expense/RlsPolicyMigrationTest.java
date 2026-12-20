package com.fenglin.cloud.expense;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 校验 PostgreSQL RLS 迁移未被遗漏：费用域为租户表，必须启用 FORCE RLS 并绑定 app.tenant_id。
 */
class RlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurity() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("ALTER TABLE expense_report ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE expense_report FORCE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
        assertTrue(sql.contains("CREATE POLICY p_expense_report_tenant ON expense_report"), sql);
        assertTrue(sql.contains(
                "ALTER TABLE expense_employee_projection ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains(
                "ALTER TABLE expense_employee_projection FORCE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains(
                "CREATE POLICY p_expense_employee_projection_tenant"), sql);
    }
}
