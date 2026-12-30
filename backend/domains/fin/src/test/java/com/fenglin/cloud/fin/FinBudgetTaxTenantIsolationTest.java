package com.fenglin.cloud.fin;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 预算与税务跨租户隔离：tnt_second 看不到 tnt_demo 的预算、发票与汇总。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_budget_tax_tenant;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinBudgetTaxTenantIsolationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void budgetAndTaxDataAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/fin/budget/budgets/bud_demo_2026"), "tnt_second", ACCOUNTANT,
                        ALL_PERMISSIONS))
                .andExpect(status().isNotFound());
        JsonNode budgets = json(get("/api/fin/budget/budgets"), "tnt_second");
        assertEquals(0, budgets.path("data").path("total").asInt());

        JsonNode invoices = json(get("/api/fin/tax/invoices"), "tnt_second");
        assertEquals(0, invoices.path("data").path("total").asInt());
        assertEquals(0.0, invoices.path("data").path("outputTax").asDouble(), 0.0001);

        mockMvc.perform(as(get("/api/fin/tax/invoices/tax_inv_out_0001"), "tnt_second",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/fin/tax/summaries/tax_sum_demo_202612"), "tnt_second",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        JsonNode demoBudgets = json(get("/api/fin/budget/budgets"), "tnt_demo");
        assertEquals(1, demoBudgets.path("data").path("total").asInt());
        JsonNode demoInvoices = json(get("/api/fin/tax/invoices"), "tnt_demo");
        assertEquals(16, demoInvoices.path("data").path("total").asInt());
    }

    private JsonNode json(MockHttpServletRequestBuilder
                                  builder, String tenantId) throws Exception {
        String body = mockMvc.perform(as(builder, tenantId, ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(body);
    }
}
