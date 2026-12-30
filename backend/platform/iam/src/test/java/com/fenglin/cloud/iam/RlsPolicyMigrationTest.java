package com.fenglin.cloud.iam;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 身份平面表 tenant_membership 的 RLS 迁移契约：登录前按 user_id 放行，选租户后按 tenant_id 收敛。
 */
class RlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurity() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("ALTER TABLE tenant_membership ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE tenant_membership FORCE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
        assertTrue(sql.contains("current_setting('app.user_id', true)"), sql);
        assertTrue(sql.contains("CREATE POLICY p_tenant_membership_access ON tenant_membership"), sql);
    }

    @Test
    void tenantRoleTablesHaveTenantIsolation() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V121__tenant_roles_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(sql.contains("ALTER TABLE iam_tenant_role ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE iam_tenant_role_permission FORCE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE iam_tenant_role_binding ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
