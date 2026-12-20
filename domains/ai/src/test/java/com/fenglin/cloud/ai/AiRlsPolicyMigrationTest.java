package com.fenglin.cloud.ai;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 智能应用域租户表 RLS 迁移契约：全部业务表均按租户启用并强制行级安全。
 */
class AiRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllAiTables() throws Exception {
        String sql = read("/db/postgresql/V100__ai_rls.sql");
        for (String table : new String[]{"ai_model_profile", "ai_observation",
                "ai_forecast_run", "ai_forecast_point", "ai_risk_model", "ai_churn_score",
                "ai_anomaly_point", "ai_risk_alert", "ai_review_rule", "ai_review_case",
                "ai_review_finding", "ai_assistant_catalog", "ai_assistant_question",
                "ai_assistant_answer", "ai_metric_projection"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
        assertTrue(!sql.contains("ALTER TABLE outbox_event"), "平台级 outbox 表不启用租户策略");
        assertTrue(!sql.contains("ALTER TABLE consumed_event"), "消费幂等表为平台级基础设施");
    }

    private String read(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
