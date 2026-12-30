package com.fenglin.cloud.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟链路：预测执行 → 置信区间 → 回测准确率 → 手动重算。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_forecast;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AiForecastSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_ai_forecast";
    private static final String[] PERMS = AiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void forecastBacktestAndRerun() throws Exception {
        mockMvc.perform(as(get("/api/ai/forecast/models?targetType=SALES"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].algorithm").value("LINEAR_REGRESSION"))
                .andExpect(jsonPath("$.data[0].targetType").value("SALES"));

        MvcResult created = mockMvc.perform(as(post("/api/ai/forecast/runs")
                                .contentType("application/json")
                                .content(AiTestSupport.forecastBody("SALES", "REGION", "rg_east",
                                        "LINEAR_REGRESSION")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.run.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.run.subjectName").value("华东"))
                .andExpect(jsonPath("$.data.run.historyPoints").value(11))
                .andExpect(jsonPath("$.data.points.length()").value(3))
                .andExpect(jsonPath("$.data.points[0].period").value("2026-12"))
                .andExpect(jsonPath("$.data.points[2].period").value("2027-02"))
                .andExpect(jsonPath("$.data.backtest.length()").value(3))
                .andExpect(jsonPath("$.data.run.accuracyRate").isNumber())
                .andReturn();
        String runId = AiTestSupport.readPath(created, "run", "id");
        double mape = Double.parseDouble(AiTestSupport.readPath(created, "run", "mape"));
        assertTrue(mape > 0 && mape < 10, "回测 MAPE 应在合理区间：" + mape);

        MvcResult points = mockMvc.perform(as(get("/api/ai/forecast/runs/" + runId), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.points[0].forecastValue").isNumber())
                .andExpect(jsonPath("$.data.points[0].lowerBound").isNumber())
                .andExpect(jsonPath("$.data.points[0].upperBound").isNumber())
                .andReturn();
        double forecast = Double.parseDouble(AiTestSupport.readPath(points, "points", 0,
                "forecastValue"));
        double lower = Double.parseDouble(AiTestSupport.readPath(points, "points", 0, "lowerBound"));
        double upper = Double.parseDouble(AiTestSupport.readPath(points, "points", 0, "upperBound"));
        assertTrue(lower < forecast && forecast < upper, "预测值应落在置信区间内");
        assertTrue(forecast > 1200000 && forecast < 1400000, "线性回归外推应在趋势区间：" + forecast);

        mockMvc.perform(as(get("/api/ai/forecast/runs/" + runId + "/accuracy"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.runId").value(runId))
                .andExpect(jsonPath("$.data.algorithm").value("LINEAR_REGRESSION"))
                .andExpect(jsonPath("$.data.backtestPoints").value(3))
                .andExpect(jsonPath("$.data.samples.length()").value(3))
                .andExpect(jsonPath("$.data.method").isNotEmpty());

        MvcResult rerun = mockMvc.perform(as(post("/api/ai/forecast/runs/" + runId + "/rerun"),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.run.triggeredBy").value("RERUN"))
                .andExpect(jsonPath("$.data.run.sourceRunId").value(runId))
                .andExpect(jsonPath("$.data.points.length()").value(3))
                .andReturn();
        assertTrue(!runId.equals(AiTestSupport.readPath(rerun, "run", "id")));

        mockMvc.perform(as(get("/api/ai/forecast/runs?targetType=SALES"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3));
        assertTrue(eventCount(AiTopics.FORECAST_COMPLETED) >= 2);
    }

    @Test
    void cashflowForecastUsesExponentialSmoothingProfile() throws Exception {
        mockMvc.perform(as(post("/api/ai/forecast/runs")
                                .contentType("application/json")
                                .content(AiTestSupport.forecastBody("CASHFLOW", "TOTAL", "all",
                                        "EXPONENTIAL_SMOOTHING")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.run.targetType").value("CASHFLOW"))
                .andExpect(jsonPath("$.data.run.algorithm").value("EXPONENTIAL_SMOOTHING"))
                .andExpect(jsonPath("$.data.run.modelCode").value("fcst_cashflow_es"))
                .andExpect(jsonPath("$.data.points.length()").value(3));
    }

    @Test
    void invalidAlgorithmOrShortHistoryIsRejected() throws Exception {
        mockMvc.perform(as(post("/api/ai/forecast/runs")
                                .contentType("application/json")
                                .content(AiTestSupport.forecastBody("SALES", "REGION", "rg_east",
                                        "NEURAL_NETWORK")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/ai/forecast/runs")
                                .contentType("application/json")
                                .content(AiTestSupport.forecastBody("SALES", "CUSTOMER",
                                        "cus_missing", "LINEAR_REGRESSION")),
                        TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
    }

    private int eventCount(String topic) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return count == null ? 0 : count;
    }
}
