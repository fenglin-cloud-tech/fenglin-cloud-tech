package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 制造域租户表 RLS 迁移契约：全部业务表均按租户启用并强制行级安全。
 */
class MomRlsPolicyMigrationTest {

    private static final String[] TABLES = {
            "mom_plant", "mom_workshop", "mom_work_center", "mom_work_center_calendar",
            "mom_material", "mom_inventory", "mom_code_sequence", "mom_bom", "mom_bom_line",
            "mom_routing", "mom_routing_operation", "mom_operation_parameter", "mom_ecn",
            "mom_ecn_line", "mom_mps", "mom_mps_line", "mom_mrp_run", "mom_mrp_demand",
            "mom_planned_order", "mom_capacity_load", "mom_schedule", "mom_production_order",
            "mom_production_order_line",
            // MOM-02 车间执行
            "mom_team", "mom_workstation", "mom_dispatch", "mom_production_report", "mom_wip",
            "mom_barcode", "mom_andon_call",
            // MOM-03 质量管理
            "mom_sampling_plan", "mom_inspection", "mom_inspection_item", "mom_ncr",
            "mom_8d_report", "mom_traceability", "mom_spc_sample",
            // MOM-04 设备与 TPM
            "mom_equipment", "mom_equipment_check_plan", "mom_equipment_check_task",
            "mom_maintenance_order", "mom_spare_part_issue", "mom_equipment_downtime",
            "mom_iot_reading",
            // MOM-V01 制造成本核算
            "mom_cost_standard", "mom_cost_standard_line", "mom_cost_collect", "mom_cost_run",
            "mom_cost_settlement", "mom_cost_variance", "mom_wip_balance"};

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllMomTables() throws Exception {
        String sql = read("/db/postgresql/V100__mom_rls.sql")
                + read("/db/postgresql/V101__mom_exec_quality_equipment_rls.sql")
                + read("/db/postgresql/V105__mom_mfg_costing_rls.sql");

        for (String table : TABLES) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void everyBusinessTableCarriesTenantId() throws Exception {
        String init = read("/db/migration/V1__init.sql")
                + read("/db/migration/V4__execution_quality_equipment.sql")
                + read("/db/migration/V6__mfg_costing.sql");
        for (String table : TABLES) {
            int start = init.indexOf("CREATE TABLE " + table + " (");
            assertTrue(start >= 0, table);
            int end = init.indexOf(");", start);
            String ddl = init.substring(start, end);
            assertTrue(ddl.contains("tenant_id"), table + " 缺少 tenant_id");
        }
    }

    private String read(String resource) throws Exception {
        try (var stream = getClass().getResourceAsStream(resource)) {
            assertTrue(stream != null, "缺少迁移文件：" + resource);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
