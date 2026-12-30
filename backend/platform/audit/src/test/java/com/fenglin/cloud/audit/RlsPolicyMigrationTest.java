package com.fenglin.cloud.audit;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审计表 RLS 迁移契约：租户只能看到本租户事件，平台管理员可跨租户检索。
 */
class RlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurity() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(sql.contains("ALTER TABLE audit_event ENABLE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("ALTER TABLE audit_event FORCE ROW LEVEL SECURITY"), sql);
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
        assertTrue(sql.contains("current_setting('app.platform_admin', true)"), sql);
        assertTrue(sql.contains("CREATE POLICY p_audit_event_access ON audit_event"), sql);
    }
}
