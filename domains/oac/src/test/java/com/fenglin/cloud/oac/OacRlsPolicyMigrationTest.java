package com.fenglin.cloud.oac;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 协同办公租户表 RLS 迁移契约：PostgreSQL 下全部业务表均启用并强制行级安全。
 */
class OacRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForOacTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__oac_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"oac_announcement_category", "oac_announcement",
                "oac_announcement_read", "oac_attachment", "oac_document_folder", "oac_document",
                "oac_document_version", "oac_meeting_room", "oac_meeting",
                "oac_meeting_participant", "oac_meeting_minutes", "oac_schedule", "oac_task",
                "oac_task_comment"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"),
                    table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
