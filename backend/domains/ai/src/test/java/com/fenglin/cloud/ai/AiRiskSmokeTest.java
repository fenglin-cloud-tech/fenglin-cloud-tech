package com.fenglin.cloud.ai;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.ai.event.AiTopics;

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟链路：流失分层 → 重算评分与特征贡献 → 经营异常检测 → 预警确认。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_risk;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AiRiskSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_ai_risk";
    private static final String[] PERMS = AiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void churnLayersAndFeatureContributions() throws Exception {
        mockMvc.perform(as(get("/api/ai/risk/churn"), TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].customerName").value("北岸实业"))
                .andExpect(jsonPath("$.data[0].level").value("HIGH"))
                .andExpect(jsonPath("$.data[0].features.length()").value(4))
                .andExpect(jsonPath("$.data[0].features[0].label").value("活跃度"));

        mockMvc.perform(as(get("/api/ai/risk/churn?level=HIGH"), TENANT, USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(as(get("/api/ai/risk/churn/cus_demo_002"), TENANT, USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("LOW"))
                .andExpect(jsonPath("$.data.score").value(2.5))
                .andExpect(jsonPath("$.data.features.length()").value(4));
    }

    @Test
    @Order(4)
    void evaluateChurnRewritesScoresAndRaisesAlert() throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/ai/risk/churn/evaluate")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.high").value(2))
                .andExpect(jsonPath("$.data.medium").value(1))
                .andExpect(jsonPath("$.data.low").value(1))
                .andExpect(jsonPath("$.data.modelCode").value("risk_churn_v1"))
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("\"customerId\":\"cus_demo_001\""));
        assertTrue(body.contains("\"score\":71.69"), body);

        Integer alerts = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_risk_alert WHERE tenant_id = ? AND risk_type = 'CHURN'
                  AND source_id = 'cus_demo_001'
                """, Integer.class, TENANT);
        assertTrue(alerts != null && alerts == 1);
        assertTrue(eventCount(AiTopics.RISK_ALERT_RAISED) >= 1);
    }

    @Test
    @Order(2)
    void anomalyDetectionFindsRevenueInventoryAndCollectionOutliers() throws Exception {
        mockMvc.perform(as(get("/api/ai/risk/anomalies"), TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));

        MvcResult detected = mockMvc.perform(as(post("/api/ai/risk/anomalies/detect")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.detected").value(4))
                .andExpect(jsonPath("$.data.high").value(3))
                .andExpect(jsonPath("$.data.medium").value(1))
                .andReturn();
        String body = detected.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("\"seriesType\":\"REVENUE\""));
        assertTrue(body.contains("\"period\":\"2026-09\""));
        assertTrue(body.contains("\"direction\":\"LOW\""));
        assertTrue(body.contains("\"severity\":\"HIGH\""));

        mockMvc.perform(as(get("/api/ai/risk/anomalies?severity=MEDIUM"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].seriesType").value("COST"));
    }

    @Test
    @Order(3)
    void alertsCanBeAcknowledgedOnceOnly() throws Exception {
        mockMvc.perform(as(get("/api/ai/risk/alerts?status=OPEN"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.id=='alert_demo_003')]").exists());

        mockMvc.perform(as(post("/api/ai/risk/alerts/alert_demo_003/ack"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.data.ackedBy").value(USER));

        mockMvc.perform(as(post("/api/ai/risk/alerts/alert_demo_003/ack"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }

    private int eventCount(String topic) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return count == null ? 0 : count;
    }
}
