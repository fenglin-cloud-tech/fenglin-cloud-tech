package com.fenglin.cloud.tenant.isolation;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 隔离迁移契约：路由表、迁移状态机表、RLS 与存量回填的迁移脚本必须存在且包含关键约束。
 */
class IsolationMigrationScriptTest {

    @Test
    void routeAndMigrationTablesMatchContract() throws Exception {
        String v130 = resource("/db/migration/V130__tenant_db_route.sql");
        assertTrue(v130.contains("CREATE TABLE tenant_db_route"), v130);
        assertTrue(v130.contains("UNIQUE (tenant_id, database_name)"), v130);
        assertTrue(v130.contains("CREATE TABLE tenant_db_instance"), v130);
        assertTrue(v130.contains("db-s"), v130);

        String v131 = resource("/db/migration/V131__tenant_isolation_migration.sql");
        assertTrue(v131.contains("CREATE TABLE tenant_isolation_migration"), v131);
        assertTrue(v131.contains("rollback_deadline"), v131);
        assertTrue(v131.contains("confirm_token"), v131);
        assertTrue(v131.contains("CLONING"), v131);
        assertTrue(v131.contains("CREATE TABLE tenant_backup"), v131);
    }

    @Test
    void rlsAndBackfillScriptsArePresent() throws Exception {
        String v133 = resource("/db/postgresql/V133__isolation_rls.sql");
        assertTrue(v133.contains("ALTER TABLE tenant_db_route ENABLE ROW LEVEL SECURITY"), v133);
        assertTrue(v133.contains("current_setting('app.platform_admin', true)"), v133);
        assertTrue(v133.contains("ALTER TABLE tenant_isolation_migration FORCE ROW LEVEL SECURITY"),
                v133);

        String v201 = resource("/db/migration/V201__tenant_route_backfill.sql");
        assertTrue(v201.contains("NOT EXISTS"), v201);
        assertTrue(v201.contains("'rte_l0_' || t.tenant_id"), v201);
    }

    private static String resource(String path) throws Exception {
        try (var stream = IsolationMigrationScriptTest.class.getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
