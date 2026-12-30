package com.fenglin.cloud.oac;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 行政服务租户表 RLS 迁移契约：PostgreSQL 下 V6 新增全部业务表均启用并强制行级安全。
 */
class OacAdminRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAdminTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V102__oac_admin_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"oac_admin_vehicle", "oac_admin_driver",
                "oac_admin_vehicle_request", "oac_admin_visitor", "oac_admin_access_pass",
                "oac_admin_supply_item", "oac_admin_supply_request",
                "oac_admin_supply_request_line", "oac_admin_supply_issue",
                "oac_admin_meal_menu", "oac_admin_meal_order", "oac_admin_meal_subsidy",
                "oac_admin_dorm_room", "oac_admin_dorm_assignment", "oac_admin_expense",
                "oac_admin_expense_claim", "oac_admin_service_catalog", "oac_admin_ticket",
                "oac_admin_ticket_log"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"),
                    table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
