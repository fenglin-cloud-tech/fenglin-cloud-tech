package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 项目域租户表 RLS 迁移契约：全部业务表均按租户启用并强制行级安全。
 */
class PmRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllPmTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__pm_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"pm_project", "pm_project_charter", "pm_wbs_node",
                "pm_task", "pm_milestone", "pm_dependency", "pm_baseline", "pm_baseline_item",
                "pm_resource_plan", "pm_project_budget", "pm_timesheet", "pm_timesheet_entry",
                "pm_issue", "pm_change_request", "pm_cost_entry", "pm_revenue",
                "pm_invoice_plan"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
