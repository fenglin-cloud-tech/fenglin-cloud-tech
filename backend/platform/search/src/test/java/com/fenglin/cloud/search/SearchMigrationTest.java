package com.fenglin.cloud.search;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 迁移契约：搜索库所有租户级表启用 PostgreSQL RLS（应用层过滤关闭时的兜底）。
 */
class SearchMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForTenantTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String table : new String[]{"search_document", "search_index_task",
                "search_query_stat", "search_suggest_term", "search_idempotency",
                "search_dlq_event"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
