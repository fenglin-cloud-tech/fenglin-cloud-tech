package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 招聘与绩效租户表 RLS 迁移契约：全部新增业务表均按租户隔离。
 */
class TalentRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForTalentTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V102__talent_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"rec_requisition", "rec_candidate", "rec_interview",
                "rec_offer", "perf_cycle", "perf_goal", "perf_key_result", "perf_review",
                "perf_calibration", "perf_result"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
