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
        String v129 = resource("/db/migration/V129__tenant_db_route.sql");
        assertTrue(v129.contains("CREATE TABLE tenant_db_route"), v129);
        assertTrue(v129.contains("UNIQUE (tenant_id, database_name)"), v129);
        assertTrue(v129.contains("CREATE TABLE tenant_db_instance"), v129);
        assertTrue(v129.contains("db-s"), v129);

        String v130 = resource("/db/migration/V130__tenant_isolation_migration.sql");
        assertTrue(v130.contains("CREATE TABLE tenant_isolation_migration"), v130);
        assertTrue(v130.contains("rollback_deadline"), v130);
        assertTrue(v130.contains("confirm_token"), v130);
        assertTrue(v130.contains("CLONING"), v130);
        assertTrue(v130.contains("CREATE TABLE tenant_backup"), v130);
    }

    @Test
    void rlsAndBackfillScriptsArePresent() throws Exception {
        String v132 = resource("/db/postgresql/V132__isolation_rls.sql");
        assertTrue(v132.contains("ALTER TABLE tenant_db_route ENABLE ROW LEVEL SECURITY"), v132);
        assertTrue(v132.contains("current_setting('app.platform_admin', true)"), v132);
        assertTrue(v132.contains("ALTER TABLE tenant_isolation_migration FORCE ROW LEVEL SECURITY"),
                v132);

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
