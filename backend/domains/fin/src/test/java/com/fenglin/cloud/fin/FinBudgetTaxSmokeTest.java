package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.fin.event.FinTopics;

import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.budgetBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.executionBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.item;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.paymentBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.summaryBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.taxInvoiceBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 端到端冒烟：预算编制 → 批准 → 执行 → 差异；销项/进项 → 增值税汇总 → 缴纳 → 凭证。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_budget_tax_smoke;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinBudgetTaxSmokeTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void budgetPreparationApprovalExecutionAndVariance() throws Exception {
        JsonNode created = json(as(post("/api/fin/budget/budgets"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(budgetBody(null, "冒烟测试月度预算", 2026, "MONTHLY", "2026-06",
                        item("660204", "le_demo", "dept_demo_fin", "CC-FIN-001", null,
                                "2026-06", 50000))), 200);
        String budgetId = created.path("data").path("id").asText();
        String itemId = created.path("data").path("items").get(0).path("id").asText();

        json(as(post("/api/fin/budget/budgets/" + budgetId + "/submit"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        json(as(post("/api/fin/budget/budgets/" + budgetId + "/approve"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS), 200);
        json(as(post("/api/fin/budget/budgets/" + budgetId + "/executions"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(executionBody(itemId, "COMMITTED", 30000, "PURCHASE", "po_smoke_001")),
                200);

        JsonNode firstVariance = json(as(get("/api/fin/budget/budgets/" + budgetId + "/variance"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(30000.0, firstVariance.path("data").path("committedAmount").asDouble(),
                0.0001);
        assertEquals(20000.0, firstVariance.path("data").path("availableAmount").asDouble(),
                0.0001);

        json(as(post("/api/fin/budget/budgets/" + budgetId + "/executions"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(executionBody(itemId, "ACTUAL", 25000, "EXPENSE", "exp_smoke_001")), 200);
        JsonNode variance = json(as(get("/api/fin/budget/budgets/" + budgetId + "/variance"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(55000.0, variance.path("data").path("usedAmount").asDouble(), 0.0001);
        assertEquals(-5000.0, variance.path("data").path("availableAmount").asDouble(), 0.0001);
        assertEquals("EXCEEDED",
                variance.path("data").path("items").get(0).path("alertLevel").asText());
        JsonNode alerts = json(as(get("/api/fin/budget/alerts?budgetId=" + budgetId),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(1, alerts.path("data").path("total").asInt());
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.BUDGET_ALERT));
    }

    @Test
    void outputInputInvoicesToVatSummaryPaymentAndVoucher() throws Exception {
        json(as(post("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(taxInvoiceBody("OUTPUT", "SX-SMOKE-202611-0001", "2026-11-06",
                        "冒烟测试客户", "VAT13", 100000)), 200);
        json(as(post("/api/fin/tax/invoices"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(taxInvoiceBody("INPUT", "JX-SMOKE-202611-0001", "2026-11-09",
                        "冒烟测试供应商", "VAT13", 20000)), 200);

        JsonNode generated = json(as(post("/api/fin/tax/summaries"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(summaryBody("2026-11", 0)), 200);
        String summaryId = generated.path("data").path("id").asText();
        assertEquals(10400.0, generated.path("data").path("vatPayable").asDouble(), 0.0001);
        assertEquals(1248.0, generated.path("data").path("surtaxAmount").asDouble(), 0.0001);
        assertEquals(11648.0, generated.path("data").path("totalPayable").asDouble(), 0.0001);

        JsonNode filed = json(as(post("/api/fin/tax/summaries/" + summaryId + "/file"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertTrue(filed.path("data").path("voucherNo").asText().startsWith("记-202611-"));

        for (String[] payment : new String[][]{{"VAT", "10400"}, {"SURTAX", "1248"}}) {
            JsonNode created = json(as(post("/api/fin/tax/payments"), "tnt_demo", ACCOUNTANT,
                    ALL_PERMISSIONS)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(paymentBody(summaryId, payment[0],
                            Double.parseDouble(payment[1]), "2026-12-10")), 200);
            JsonNode confirmed = json(as(post("/api/fin/tax/payments/"
                            + created.path("data").path("id").asText() + "/confirm"), "tnt_demo",
                    MANAGER, ALL_PERMISSIONS), 200);
            assertTrue(confirmed.path("data").path("voucherNo").asText().startsWith("记-202612-"));
        }
        JsonNode paid = json(as(get("/api/fin/tax/summaries/" + summaryId), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("PAID", paid.path("data").path("status").asText());
        assertEquals(11648.0, paid.path("data").path("paidAmount").asDouble(), 0.0001);
        assertEquals(2, count("SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = 'tnt_demo'"
                + " AND source = 'TAX_PAYMENT' AND source_ref LIKE 'tpay_%'"));
        assertEquals(0, count("SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = 'tnt_demo'"
                + " AND source IN ('TAX_SUMMARY', 'TAX_PAYMENT') AND total_debit <> total_credit"));
    }

    private double voucherTotal(String voucherNo) {
        BigDecimal total = jdbc.queryForObject("""
                SELECT total_debit FROM fin_voucher WHERE tenant_id = 'tnt_demo' AND voucher_no = ?
                """, BigDecimal.class, voucherNo);
        return total == null ? 0 : total.doubleValue();
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private JsonNode json(MockHttpServletRequestBuilder builder, int expectedStatus)
            throws Exception {
        String body = mockMvc.perform(builder)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(body);
    }
}
