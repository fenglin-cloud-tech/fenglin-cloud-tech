package com.fenglin.cloud.fin;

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
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.checkBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.executionBody;
import static com.fenglin.cloud.fin.FinBudgetTaxTestSupport.item;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 全面预算：版本状态机、执行数与差异、预警事件幂等、预算检查。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_budget_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinBudgetFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void versionStateMachineEnforcesOrderAndPublishesSingleApprovedEvent() throws Exception {
        String items = item("660204", "le_demo", "dept_demo_rd", "CC-RD-001", null,
                "2026-03", 10000)
                + "," + item("660201", "le_demo", "dept_demo_rd", "CC-RD-001", "PRJ-2026-001",
                "2026-03", 20000);
        JsonNode created = json(as(post("/api/fin/budget/budgets"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(budgetBody(null, "集成测试年度预算", 2026, "ANNUAL", "2026", items)), 200);
        String budgetId = created.path("data").path("id").asText();
        String budgetNo = created.path("data").path("budgetNo").asText();
        assertEquals("DRAFT", created.path("data").path("status").asText());
        assertEquals(30000.0, created.path("data").path("totalAmount").asDouble(), 0.0001);
        assertEquals(2, created.path("data").path("items").size());
        String itemId = created.path("data").path("items").get(0).path("id").asText();

        mockMvc.perform(as(post("/api/fin/budget/budgets/" + budgetId + "/approve"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        mockMvc.perform(as(post("/api/fin/budget/budgets/" + budgetId + "/lock"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());

        JsonNode submitted = json(as(post("/api/fin/budget/budgets/" + budgetId + "/submit"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals("SUBMITTED", submitted.path("data").path("status").asText());

        JsonNode approved = json(as(post("/api/fin/budget/budgets/" + budgetId + "/approve"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("APPROVED", approved.path("data").path("status").asText());
        mockMvc.perform(as(post("/api/fin/budget/budgets/" + budgetId + "/approve"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());

        JsonNode locked = json(as(post("/api/fin/budget/budgets/" + budgetId + "/lock"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("LOCKED", locked.path("data").path("status").asText());

        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                FinTopics.BUDGET_APPROVED, "%" + budgetNo + "%"));
        json(as(post("/api/fin/budget/budgets/" + budgetId + "/executions"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(executionBody(itemId, "ACTUAL", 5000, "EXPENSE", "exp_locked_001")), 200);
    }

    @Test
    void executionsProduceVarianceAndIdempotentAlerts() throws Exception {
        JsonNode created = json(as(post("/api/fin/budget/budgets"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(budgetBody(null, "集成测试月度预算", 2026, "MONTHLY", "2026-04",
                        item("660204", "le_demo", "dept_demo_fin", "CC-FIN-001", null,
                                "2026-04", 10000))), 200);
        String budgetId = created.path("data").path("id").asText();
        String itemId = created.path("data").path("items").get(0).path("id").asText();
        json(as(post("/api/fin/budget/budgets/" + budgetId + "/submit"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        json(as(post("/api/fin/budget/budgets/" + budgetId + "/approve"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS), 200);

        JsonNode first = json(as(post("/api/fin/budget/budgets/" + budgetId + "/executions"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(executionBody(itemId, "ACTUAL", 9500, "EXPENSE", "exp_budget_001")), 200);
        String executionId = first.path("data").path("id").asText();
        JsonNode repeated = json(as(post("/api/fin/budget/budgets/" + budgetId + "/executions"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(executionBody(itemId, "ACTUAL", 9500, "EXPENSE", "exp_budget_001")), 200);
        assertEquals(executionId, repeated.path("data").path("id").asText());
        assertEquals(1, count("SELECT COUNT(*) FROM fin_budget_execution WHERE budget_id = ?",
                budgetId));

        JsonNode warning = json(as(get("/api/fin/budget/alerts?budgetId=" + budgetId),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(1, warning.path("data").path("total").asInt());
        assertEquals("WARNING", warning.path("data").path("items").get(0).path("level").asText());

        json(as(post("/api/fin/budget/budgets/" + budgetId + "/executions"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(executionBody(itemId, "ACTUAL", 1000, "EXPENSE", "exp_budget_002")), 200);

        JsonNode variance = json(as(get("/api/fin/budget/budgets/" + budgetId + "/variance"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(10000.0, variance.path("data").path("budgetAmount").asDouble(), 0.0001);
        assertEquals(10500.0, variance.path("data").path("actualAmount").asDouble(), 0.0001);
        assertEquals(-500.0, variance.path("data").path("availableAmount").asDouble(), 0.0001);
        assertEquals(-500.0,
                variance.path("data").path("items").get(0).path("varianceAmount").asDouble(),
                0.0001);
        assertEquals(2, variance.path("data").path("alertCount").asInt());
        assertEquals("EXCEEDED",
                variance.path("data").path("items").get(0).path("alertLevel").asText());

        assertEquals(2, count("SELECT COUNT(*) FROM fin_budget_alert WHERE budget_id = ?",
                budgetId));
        assertEquals(2, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                FinTopics.BUDGET_ALERT, "%" + budgetId + "%"));
    }

    @Test
    void budgetCheckReadsApprovedBudgetAndReportsAvailability() throws Exception {
        JsonNode sufficient = json(as(post("/api/fin/budget/check"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(checkBody("660204", "le_demo", "dept_demo_rd", "CC-RD-001", null,
                        "2026-01", 3000)), 200);
        assertFalse(sufficient.path("data").path("enforced").asBoolean());
        assertTrue(sufficient.path("data").path("budgetFound").asBoolean());
        assertTrue(sufficient.path("data").path("sufficient").asBoolean());
        assertEquals(20000.0, sufficient.path("data").path("budgetAmount").asDouble(), 0.0001);
        assertEquals(15000.0, sufficient.path("data").path("usedAmount").asDouble(), 0.0001);
        assertEquals(5000.0, sufficient.path("data").path("availableAmount").asDouble(), 0.0001);

        JsonNode insufficient = json(as(post("/api/fin/budget/check"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(checkBody("660204", "le_demo", "dept_demo_rd", "CC-RD-001", null,
                        "2026-01", 8000)), 200);
        assertFalse(insufficient.path("data").path("sufficient").asBoolean());
        assertEquals(-3000.0, insufficient.path("data").path("remainingAfter").asDouble(), 0.0001);

        JsonNode unmatched = json(as(post("/api/fin/budget/check"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(checkBody("660204", "le_demo", "dept_demo_hr", null, null,
                        "2026-01", 8000)), 200);
        assertFalse(unmatched.path("data").path("budgetFound").asBoolean());
        assertTrue(unmatched.path("data").path("sufficient").asBoolean());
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
