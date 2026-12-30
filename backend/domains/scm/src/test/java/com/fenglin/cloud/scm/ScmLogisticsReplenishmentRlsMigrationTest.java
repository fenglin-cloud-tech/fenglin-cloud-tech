package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 供应链第二批次租户表 RLS 迁移契约：物流与运输、需求计划与补货全部业务表
 * 均按租户启用并强制行级安全，与 V100__scm_rls.sql 口径一致。
 */
class ScmLogisticsReplenishmentRlsMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForLogisticsAndReplenishmentTables()
            throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V101__scm_logistics_replenishment_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        String[] tables = {"scm_carrier", "scm_carrier_lane", "scm_transport_plan",
                "scm_transport_plan_line", "scm_shipment", "scm_shipment_line",
                "scm_shipment_track", "scm_freight_settlement", "scm_freight_settlement_line",
                "scm_transport_exception", "scm_demand_history", "scm_demand_forecast",
                "scm_demand_forecast_line", "scm_safety_stock_policy",
                "scm_replenishment_policy", "scm_replenishment_suggestion", "scm_shortage_alert"};
        for (String table : tables) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
            assertTrue(sql.contains("WITH CHECK (tenant_id = current_setting('app.tenant_id', true))"),
                    table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void everyNewBusinessTableCarriesTenantColumn() throws Exception {
        for (String resource : new String[]{"/db/migration/V4__logistics.sql",
                "/db/migration/V5__replenishment.sql"}) {
            String sql;
            try (var stream = getClass().getResourceAsStream(resource)) {
                sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            long tables = sql.lines().filter(line -> line.startsWith("CREATE TABLE "))
                    .count();
            long tenantColumns = sql.lines()
                    .filter(line -> line.contains("tenant_id") && line.contains("NOT NULL"))
                    .count();
            assertTrue(tables > 0, resource);
            assertTrue(tenantColumns >= tables,
                    resource + " 存在未带 tenant_id 的业务表：" + tables + "/" + tenantColumns);
        }
    }
}
