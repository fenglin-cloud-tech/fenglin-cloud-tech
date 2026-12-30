package com.fenglin.cloud.fin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.budgetBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.item;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 预算与税务最小权限：查询、维护、审批、申报分别由独立权限点控制。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_budget_tax_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinBudgetTaxPermissionTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void budgetReadWriteAndApproveAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/fin/budget/budgets"), "tnt_demo", ACCOUNTANT, "fin:tax:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/budget/budgets"), "tnt_demo", ACCOUNTANT,
                        "fin:budget:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/budget/budgets"), "tnt_demo", ACCOUNTANT,
                        "fin:budget:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(budgetBody(null, "权限测试预算", 2026, "MONTHLY", "2026-08",
                                item("660204", "le_demo", "dept_demo_fin", "CC-FIN-001", null,
                                        "2026-08", 1000))))
                .andExpect(status().isForbidden());

        String created = mockMvc.perform(as(post("/api/fin/budget/budgets"), "tnt_demo",
                        ACCOUNTANT, "fin:budget:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(budgetBody(null, "权限测试预算", 2026, "MONTHLY", "2026-08",
                                item("660204", "le_demo", "dept_demo_fin", "CC-FIN-001", null,
                                        "2026-08", 1000))))
                .andExpect(status().isOk())
                .andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String budgetId = MAPPER.readTree(created).path("data").path("id").asText();
        mockMvc.perform(as(post("/api/fin/budget/budgets/" + budgetId + "/submit"), "tnt_demo",
                        ACCOUNTANT, "fin:budget:write"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/budget/budgets/" + budgetId + "/approve"), "tnt_demo",
                        ACCOUNTANT, "fin:budget:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/budget/budgets/" + budgetId + "/approve"), "tnt_demo",
                        ACCOUNTANT, "fin:budget:approve"))
                .andExpect(status().isOk());
    }

    @Test
    void taxReadWriteAndFileAreSeparated() throws Exception {
        mockMvc.perform(as(get("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT,
                        "fin:budget:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT, "fin:tax:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT, "fin:tax:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"direction":"OUTPUT","invoiceNo":"SX-PERM-001","invoiceType":"SPECIAL",
                                 "invoiceDate":"2026-12-22","partnerName":"权限测试客户",
                                 "taxCode":"VAT13","currency":"CNY","amountNet":1000}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/tax/summaries/tax_sum_demo_202612/file"), "tnt_demo",
                        ACCOUNTANT, "fin:tax:write"))
                .andExpect(status().isForbidden());
    }
}
