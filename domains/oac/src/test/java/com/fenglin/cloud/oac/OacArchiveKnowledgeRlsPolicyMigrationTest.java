package com.fenglin.cloud.oac;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 档案与知识库租户表 RLS 迁移契约：PostgreSQL 下全部新增业务表均启用并强制行级安全。
 */
class OacArchiveKnowledgeRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForNewTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V101__oac_archive_knowledge_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"oac_archive_category", "oac_archive_record",
                "oac_archive_version", "oac_archive_borrow", "oac_archive_access_log",
                "oac_knowledge_space", "oac_knowledge_category", "oac_knowledge_article",
                "oac_knowledge_article_version", "oac_knowledge_comment"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"),
                    table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
