package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工作台租户表 RLS 迁移契约：待办、消息、应用注册表、订阅记录、动态均按租户隔离。
 */
class RlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllWorkbenchTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"wb_todo", "wb_message", "wb_app",
                "wb_app_subscription", "wb_activity"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void newTodoAndMessageTablesAreAlsoCovered() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V125__todo_message_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String table : new String[]{"wb_todo_action_log", "wb_message_recipient",
                "wb_message_preference", "wb_message_receipt", "wb_idempotency"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
        }
    }
}
