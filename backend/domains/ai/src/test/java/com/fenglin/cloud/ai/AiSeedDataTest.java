package com.fenglin.cloud.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 演示种子覆盖：预测样本序列与批次、流失分层、异常点、审单建议、问答口径目录。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class AiSeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void forecastSeedCoversSubjectsAndBacktest() {
        assertEquals(88, count("ai_observation", "tnt_demo"));
        assertEquals(22, count("ai_observation", "tnt_second"));
        assertEquals(3, jdbc.queryForObject("""
                SELECT COUNT(DISTINCT subject_id) FROM ai_observation
                WHERE tenant_id = 'tnt_demo' AND series_type = 'SALES'
                """, Integer.class));
        assertEquals(1, count("ai_forecast_run", "tnt_demo"));
        assertEquals(3, jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_forecast_point WHERE tenant_id = 'tnt_demo'",
                Integer.class));
        BigDecimal mape = jdbc.queryForObject("""
                SELECT mape FROM ai_forecast_run WHERE tenant_id = 'tnt_demo'
                """, BigDecimal.class);
        assertTrue(mape != null && mape.compareTo(BigDecimal.ZERO) > 0);
        assertEquals(3, count("ai_model_profile", "tnt_demo"));
    }

    @Test
    void churnAndAnomalySeedsCoverAllLevels() {
        assertEquals(2, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_churn_score WHERE tenant_id = 'tnt_demo' AND level = 'HIGH'
                """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_churn_score WHERE tenant_id = 'tnt_demo' AND level = 'MEDIUM'
                """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_churn_score WHERE tenant_id = 'tnt_demo' AND level = 'LOW'
                """, Integer.class));
        assertEquals(4, count("ai_anomaly_point", "tnt_demo"));
        assertEquals(3, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_anomaly_point WHERE tenant_id = 'tnt_demo'
                  AND severity = 'HIGH'
                """, Integer.class));
        assertEquals(3, count("ai_risk_alert", "tnt_demo"));
        assertEquals(2, count("ai_risk_model", "tnt_demo"));
    }

    @Test
    void reviewSeedsCoverRulesCasesAndFindings() {
        assertEquals(6, count("ai_review_rule", "tnt_demo"));
        assertEquals(4, count("ai_review_case", "tnt_demo"));
        assertEquals(6, count("ai_review_finding", "tnt_demo"));
        assertEquals(2, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_review_case WHERE tenant_id = 'tnt_demo'
                  AND status = 'PENDING' AND risk_level = 'HIGH'
                """, Integer.class));
        assertEquals(1, count("ai_review_case", "tnt_second"));
    }

    @Test
    void assistantSeedsCoverCatalogAndAnswers() {
        assertEquals(7, count("ai_assistant_catalog", "tnt_demo"));
        assertEquals(7, count("ai_assistant_catalog", "tnt_second"));
        assertEquals(3, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_assistant_catalog WHERE tenant_id = 'tnt_demo'
                  AND source_type = 'BI_METRIC'
                """, Integer.class));
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_assistant_question WHERE tenant_id = 'tnt_demo'",
                Integer.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_assistant_question WHERE tenant_id = 'tnt_demo'
                  AND status = 'NO_DATA'
                """, Integer.class));
    }

    private int count(String table, String tenantId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        return value == null ? 0 : value;
    }
}
