package com.fenglin.cloud.grc;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 法务与审计租户表 RLS 迁移契约：全部业务表均带 tenant_id 并按租户启用、强制行级安全。
 */
class GrcLegalAuditRlsPolicyMigrationTest {

    private static final String[] TABLES = {
            // GRC-02 法务与诉讼
            "grc_legal_law_firm", "grc_legal_lawyer", "grc_legal_case", "grc_legal_case_stage",
            "grc_legal_fee", "grc_legal_recovery", "grc_legal_consultation", "grc_legal_ip_asset",
            "grc_legal_risk",
            // GRC-03 内控与审计
            "grc_audit_risk", "grc_audit_process", "grc_audit_control_point", "grc_audit_plan",
            "grc_audit_project", "grc_audit_workpaper", "grc_audit_finding",
            "grc_audit_rectification", "grc_audit_report", "grc_audit_investigation"};

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllTables() throws Exception {
        String sql = read("/db/postgresql/V101__grc_legal_audit_rls.sql");
        for (String table : TABLES) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void everyBusinessTableCarriesTenantId() throws Exception {
        String init = read("/db/migration/V4__legal_audit.sql");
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
