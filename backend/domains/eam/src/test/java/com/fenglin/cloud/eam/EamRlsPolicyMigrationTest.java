package com.fenglin.cloud.eam;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户表 RLS 迁移契约：固定资产与设施空间全部业务表均按租户隔离。
 */
class EamRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAssetTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V100__eam_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"eam_asset_category", "eam_location", "eam_asset_source",
                "eam_asset", "eam_asset_accessory", "eam_asset_event", "eam_depreciation_run",
                "eam_depreciation_detail", "eam_inventory_plan", "eam_inventory_task"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void postgresMigrationEnablesRowLevelSecurityForFacilityTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V101__eam_facility_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"eam_building", "eam_floor", "eam_room",
                "eam_workstation", "eam_meeting_room", "eam_room_booking", "eam_access_rule",
                "eam_access_record", "eam_visitor", "eam_energy_meter", "eam_energy_reading",
                "eam_energy_allocation", "eam_facility_work_order"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
