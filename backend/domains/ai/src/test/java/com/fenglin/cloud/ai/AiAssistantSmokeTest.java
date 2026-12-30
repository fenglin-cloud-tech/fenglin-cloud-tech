package com.fenglin.cloud.ai;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.ai.event.AiTopics;

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟链路：口径检索 → 数据查询 → 带来源与口径引用的回答；无数据时不编造。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_assistant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AiAssistantSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_ai_assistant";
    private static final String[] PERMS = AiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void catalogExposesMetricAndAiCalibers() throws Exception {
        mockMvc.perform(as(get("/api/ai/assistant/catalog"), TENANT, USER, "FINANCE_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(7))
                .andExpect(jsonPath("$.data[?(@.code=='metric_revenue')].sourceType")
                        .value("BI_METRIC"))
                .andExpect(jsonPath("$.data[?(@.code=='forecast_sales')].category")
                        .value("FORECAST"));
    }

    @Test
    void forecastQuestionAnswersWithSourcesAndCaliber() throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/ai/assistant/questions")
                                .contentType("application/json")
                                .content("{\"question\":\"华东区域下一季度销售预测是多少？\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ANSWERED"))
                .andExpect(jsonPath("$.data.intent").value("FORECAST"))
                .andExpect(jsonPath("$.data.category").value("FORECAST"))
                .andExpect(jsonPath("$.data.sources.length()").value(2))
                .andExpect(jsonPath("$.data.sources[0].type").value("FORECAST_RUN"))
                .andExpect(jsonPath("$.data.calibers.length()").value(1))
                .andExpect(jsonPath("$.data.calibers[0].code").value("forecast_sales"))
                .andExpect(jsonPath("$.data.confidence").value(0.92))
                .andReturn();
        String answer = AiTestSupport.readField(result, "answer");
        assertTrue(answer.contains("MAPE"), answer);
        assertTrue(answer.contains("1,308,900.00"), answer);
        assertFalse(answer.contains("null"));
    }

    @Test
    void metricQuestionUsesTenantObservationAndCaliberVersion() throws Exception {
        mockMvc.perform(as(post("/api/ai/assistant/questions")
                                .contentType("application/json")
                                .content("{\"question\":\"本季度营业收入是多少？\"}"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("METRIC"))
                .andExpect(jsonPath("$.data.sources.length()").value(2))
                .andExpect(jsonPath("$.data.calibers[0].code").value("metric_revenue"))
                .andExpect(jsonPath("$.data.answer").value(Matchers.containsString(
                        "1,190,000.00")));
    }

    @Test
    void unknownEntityReturnsNoDataWithoutFabrication() throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/ai/assistant/questions")
                                .contentType("application/json")
                                .content("{\"question\":\"昨天火星基地的收入是多少？\"}"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NO_DATA"))
                .andExpect(jsonPath("$.data.sources.length()").value(0))
                .andExpect(jsonPath("$.data.calibers.length()").value(0))
                .andExpect(jsonPath("$.data.confidence").value(0.0))
                .andReturn();
        String answer = AiTestSupport.readField(result, "answer");
        assertTrue(answer.contains("无法给出结论"), answer);
        assertFalse(answer.matches(".*[0-9].*"), "无数据答案不得包含任何数值：" + answer);
    }

    @Test
    void riskAndReviewQuestionsAreGroundedInDomainData() throws Exception {
        mockMvc.perform(as(post("/api/ai/assistant/questions")
                                .contentType("application/json")
                                .content("{\"question\":\"哪些客户有流失风险？\"}"),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("CHURN"))
                .andExpect(jsonPath("$.data.answer").value(Matchers
                        .containsString("高风险 2 家")))
                .andExpect(jsonPath("$.data.calibers[0].code").value("risk_churn"));

        mockMvc.perform(as(post("/api/ai/assistant/questions")
                                .contentType("application/json")
                                .content("{\"question\":\"当前有哪些审单建议需要人工确认？\"}"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.intent").value("REVIEW"))
                .andExpect(jsonPath("$.data.answer").value(Matchers
                        .containsString("不会自动过账")))
                .andExpect(jsonPath("$.data.calibers[0].code").value("audit_expense"));

        mockMvc.perform(as(get("/api/ai/assistant/questions"), TENANT, USER, "FINANCE_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(
                        Matchers.greaterThanOrEqualTo(3)));

        String questionId = "q_demo_001";
        mockMvc.perform(as(get("/api/ai/assistant/questions/" + questionId), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.questionNo").value("QA202612180001"))
                .andExpect(jsonPath("$.data.sources.length()").value(2));

        Integer answered = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_assistant_question WHERE tenant_id = ? AND status = 'ANSWERED'
                """, Integer.class, TENANT);
        assertTrue(answered != null && answered >= 2);
        assertTrue(eventCount(AiTopics.ASSISTANT_ANSWERED) >= 2);
    }

    private int eventCount(String topic) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return count == null ? 0 : count;
    }
}
