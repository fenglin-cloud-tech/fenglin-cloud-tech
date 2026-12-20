package com.fenglin.cloud.bi;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据域租户表 RLS 迁移契约：全部业务表均按租户启用并强制行级安全。
 */
class BiRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllBiTables() throws Exception {
        String sql = read("/db/postgresql/V100__bi_rls.sql");
        for (String table : new String[]{"bi_dataset", "bi_dataset_field", "bi_dataset_row",
                "bi_semantic_model", "bi_report", "bi_report_schedule", "bi_report_run",
                "bi_dashboard", "bi_dashboard_widget", "bi_dashboard_version", "bi_metric",
                "bi_metric_version", "bi_metric_lineage", "bi_data_asset", "bi_quality_rule",
                "bi_quality_check", "bi_glossary_term", "bi_metric_projection"}) {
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
