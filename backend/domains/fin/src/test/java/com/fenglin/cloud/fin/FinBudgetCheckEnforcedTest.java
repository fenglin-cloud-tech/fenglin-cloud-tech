package com.fenglin.cloud.fin;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.checkBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 预算检查强控开关：开启后预算不足直接返回 422，可用时返回 enforced=true。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_budget_enforced;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.fin.budget.check-enabled=true"
})
@AutoConfigureMockMvc
class FinBudgetCheckEnforcedTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exceededBudgetIsRejectedWhenEnforcementIsOn() throws Exception {
        mockMvc.perform(as(post("/api/fin/budget/check"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkBody("660204", "le_demo", "dept_demo_rd", "CC-RD-001",
                                null, "2026-01", 8000)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL100422"))
                .andExpect(jsonPath("$.message").value(Matchers.containsString("预算不足")));
    }

    @Test
    void availableBudgetPassesWithEnforcedFlag() throws Exception {
        mockMvc.perform(as(post("/api/fin/budget/check"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkBody("660204", "le_demo", "dept_demo_rd", "CC-RD-001",
                                null, "2026-01", 3000)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enforced").value(true))
                .andExpect(jsonPath("$.data.sufficient").value(true));
    }
}
