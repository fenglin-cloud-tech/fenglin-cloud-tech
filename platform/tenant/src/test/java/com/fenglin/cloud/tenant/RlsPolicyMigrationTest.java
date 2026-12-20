package com.fenglin.cloud.tenant;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户注册表 RLS 迁移契约：租户上下文只能看到本租户，平台管理员未选租户时可全量读取。
 */
class RlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurity() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("ALTER TABLE tenant ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE tenant FORCE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
        assertTrue(sql.contains("current_setting('app.platform_admin', true)"), sql);
        assertTrue(sql.contains("CREATE POLICY p_tenant_access ON tenant"), sql);
    }

    @Test
    void suiteTablesHaveTenantIsolation() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V123__suite_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(sql.contains("ALTER TABLE tenant_suite_install ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE tenant_unit_subscription FORCE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE tenant_entitlement ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE tenant_provisioning ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("current_setting('app.platform_admin', true)"), sql);
    }
}
