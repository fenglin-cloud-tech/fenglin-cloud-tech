package com.fenglin.cloud.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 租户隔离：预测批次、流失评分、审单批次与问答记录均按租户过滤，跨租户详情 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AiTenantIsolationTest {

    private static final String TENANT = "tnt_second";
    private static final String USER = "u_ai_second";
    private static final String[] PERMS = AiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void forecastRunsAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/ai/forecast/runs"), TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(as(get("/api/ai/forecast/runs/fcst_demo_run_001"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void churnScoresAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/ai/risk/churn"), TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].customerId").value("cus_second_001"));

        mockMvc.perform(as(get("/api/ai/risk/churn/cus_demo_001"), TENANT, USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void reviewCasesAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/ai/audit/cases"), TENANT, USER, "FINANCE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].caseNo").value("AIC202612040001"));

        mockMvc.perform(as(get("/api/ai/audit/cases/case_demo_con_001"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void assistantHistoryIsTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/ai/assistant/questions"), TENANT, USER, "FINANCE_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].questionNo").value("QA202612180101"));

        mockMvc.perform(as(get("/api/ai/assistant/questions/q_demo_001"), TENANT, USER,
                        "FINANCE_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }
}
