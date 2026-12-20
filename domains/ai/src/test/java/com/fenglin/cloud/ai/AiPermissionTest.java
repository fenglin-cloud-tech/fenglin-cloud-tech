package com.fenglin.cloud.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点：读权限与执行/审单确认权限分离；平台管理员默认放行；缺少租户上下文 401。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AiPermissionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_ai_permission";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void forecastReadCannotRunOrAdjustModel() throws Exception {
        mockMvc.perform(as(get("/api/ai/forecast/models"), TENANT, USER, "FINANCE_VIEWER",
                        "ai:forecast:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(as(post("/api/ai/forecast/runs")
                                .contentType("application/json")
                                .content(AiTestSupport.forecastBody("SALES", "REGION", "rg_east",
                                        "MOVING_AVERAGE")),
                        TENANT, USER, "FINANCE_VIEWER", "ai:forecast:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(put("/api/ai/forecast/models/mdl_fcst_sales_lr_tnt_demo")
                                .contentType("application/json")
                                .content("{\"severity\":\"HIGH\"}"),
                        TENANT, USER, "FINANCE_VIEWER", "ai:forecast:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void auditReadCannotReviewCases() throws Exception {
        mockMvc.perform(as(get("/api/ai/audit/cases"), TENANT, USER, "FINANCE_ACCOUNTANT",
                        "ai:audit:read"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/ai/audit/cases/case_demo_exp_001/review")
                                .contentType("application/json")
                                .content("{\"decision\":\"CONFIRM\"}"),
                        TENANT, USER, "FINANCE_ACCOUNTANT", "ai:audit:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(put("/api/ai/audit/rules/rrule_rule_expense_limit_tnt_demo")
                                .contentType("application/json")
                                .content("{\"severity\":\"MEDIUM\"}"),
                        TENANT, USER, "FINANCE_ACCOUNTANT", "ai:audit:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void riskAndAssistantRequireTheirOwnPermissions() throws Exception {
        mockMvc.perform(as(get("/api/ai/risk/churn"), TENANT, USER, "EMPLOYEE"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/ai/assistant/catalog"), TENANT, USER, "EMPLOYEE"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/ai/risk/churn"), TENANT, USER, "SALES_MANAGER",
                        "ai:risk:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/ai/assistant/questions")
                                .contentType("application/json")
                                .content("{\"question\":\"华东区域下一季度销售预测是多少？\"}"),
                        TENANT, USER, "EMPLOYEE", "ai:assistant:ask"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ANSWERED"));
    }

    @Test
    void platformAdminBypassesFineGrainedChecks() throws Exception {
        mockMvc.perform(as(get("/api/ai/risk/alerts"), TENANT, USER, "PLATFORM_ADMIN"))
                .andExpect(status().isOk());
        mockMvc.perform(as(get("/api/ai/audit/rules"), TENANT, USER, "PLATFORM_ADMIN"))
                .andExpect(status().isOk());
    }

    @Test
    void missingTenantContextIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/ai/forecast/models")
                        .header("X-FL-User", USER)
                        .header("X-FL-Perms", "ai:forecast:read"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("FL100401"));
    }
}
