package com.fenglin.cloud.tenant;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户套件/权益表 RLS 契约。
 */
class TenantSuiteRlsPolicyMigrationTest {

    @Test
    void postgresMigrationCoversSuiteAndEntitlementTables() throws Exception {
        String sql = read("/db/postgresql/V123__suite_rls.sql");
        for (String table : new String[]{"tenant_suite_install", "tenant_suite_install_step",
                "tenant_unit_subscription", "tenant_entitlement", "tenant_feature_flag",
                "tenant_provisioning"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    private String read(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
