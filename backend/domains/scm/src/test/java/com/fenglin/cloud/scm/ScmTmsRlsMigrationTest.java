package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 物流 MVP 租户隔离契约：V8 新增的 TMS/计费表全部带 tenant_id，
 * PostgreSQL V102 迁移逐表启用并强制 RLS，等保三级要求不依赖应用层自觉。
 */
class ScmTmsRlsMigrationTest {

    @Test
    void postgresMigrationEnablesRlsForEveryTmsAndFreightTable() throws Exception {
        String sql = resource("/db/postgresql/V102__scm_tms_freight_rls.sql");
        String[] tables = {"scm_tms_order", "scm_tms_order_line", "scm_tms_vehicle",
                "scm_tms_driver_shift", "scm_tms_dispatch", "scm_tms_occupancy",
                "scm_tms_dispatch_line", "scm_tms_route", "scm_tms_route_stop",
                "scm_tms_segment", "scm_tms_position", "scm_tms_geofence", "scm_tms_alert",
                "scm_tms_temperature", "scm_freight_rule", "scm_freight_rate",
                "scm_freight_surcharge", "scm_freight_calc", "scm_freight_calc_line",
                "scm_freight_recon", "scm_freight_recon_line"};
        for (String table : tables) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), "tenant session var");
    }

    @Test
    void everyTmsTableCarriesTenantColumn() throws Exception {
        String sql = resource("/db/migration/V8__tms_freight.sql");
        long tables = sql.lines().filter(line -> line.startsWith("CREATE TABLE ")).count();
        long tenantColumns = sql.lines()
                .filter(line -> line.contains("tenant_id") && line.contains("NOT NULL")).count();
        assertTrue(tables >= 21, "V8 应创建 21 张表，实际：" + tables);
        assertTrue(tenantColumns >= tables,
                "存在未带 tenant_id 的业务表：" + tables + "/" + tenantColumns);
    }

    private String resource(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
