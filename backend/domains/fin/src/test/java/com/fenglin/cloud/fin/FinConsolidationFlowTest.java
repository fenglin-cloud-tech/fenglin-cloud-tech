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

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.consolidationRunBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.internalTransactionBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集团合并：合并架构 → 内部交易 → 往来对账 → 抵消分录 → 合并三大报表与多口径披露。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_consolidation_flow;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinConsolidationFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void internalTransactionsReconcileAndConsolidatedStatements() throws Exception {
        JsonNode entities = json(as(get("/api/fin/consolidation/entities"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(3, entities.path("data").path("total").asInt());
        assertEquals(3, entities.path("data").path("fullCount").asInt());
        JsonNode subB = null;
        for (JsonNode item : entities.path("data").path("items")) {
            if ("le_sub_b".equals(item.path("code").asText())) {
                subB = item;
            }
        }
        assertEquals(80.0, subB.path("effectivePct").asDouble(), 0.0001);

        JsonNode reconciliation = json(as(post("/api/fin/consolidation/internal-transactions"
                + "/reconcile?periodNo=2026-11"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(3, reconciliation.path("data").path("pairCount").asInt());
        assertEquals(2, reconciliation.path("data").path("matchedCount").asInt());
        assertEquals(1, reconciliation.path("data").path("differentCount").asInt());
        assertEquals(500000.0, reconciliation.path("data").path("totalAmount").asDouble(), 0.0001);
        assertEquals(20000.0,
                reconciliation.path("data").path("totalDifference").asDouble(), 0.0001);

        JsonNode run = json(as(post("/api/fin/consolidation/runs"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(consolidationRunBody("2026-11")), 200);
        JsonNode data = run.path("data");
        String runId = data.path("id").asText();
        assertEquals("COMPLETED", data.path("status").asText());
        assertEquals(3, data.path("entityCount").asInt());
        assertEquals(14, data.path("eliminationCount").asInt());
        assertEquals(4710000.0, data.path("totalAssets").asDouble(), 0.0001);
        assertEquals(1620000.0, data.path("totalLiabilities").asDouble(), 0.0001);
        assertEquals(3090000.0, data.path("totalEquity").asDouble(), 0.0001);
        assertEquals(4520000.0, data.path("revenue").asDouble(), 0.0001);
        assertEquals(1250000.0, data.path("profit").asDouble(), 0.0001);
        assertTrue(data.path("balanced").asBoolean());
        assertEquals(2, data.path("calibers").size());
        assertEquals(6, data.path("statements").size());
        assertEquals(14, data.path("eliminations").size());

        JsonNode balanceSheet = statement(data, "BS", "STATUTORY");
        JsonNode goodwill = line(balanceSheet, "1801");
        assertEquals(840000.0, goodwill.path("consolidatedAmount").asDouble(), 0.0001);
        JsonNode investment = line(balanceSheet, "1511");
        assertEquals(0.0, investment.path("consolidatedAmount").asDouble(), 0.0001);
        assertEquals(4710000.0, balanceSheet.path("totalAmount").asDouble(), 0.0001);

        JsonNode managementProfit = statement(data, "PL", "MANAGEMENT");
        assertEquals(1350000.0, managementProfit.path("totalAmount").asDouble(), 0.0001);
        JsonNode statutoryProfit = statement(data, "PL", "STATUTORY");
        assertEquals(4520000.0, line(statutoryProfit, "6001")
                .path("consolidatedAmount").asDouble(), 0.0001);
        assertEquals(1250000.0, statutoryProfit.path("totalAmount").asDouble(), 0.0001);

        JsonNode cashFlow = statement(data, "CF", "STATUTORY");
        assertEquals(520000.0, cashFlow.path("totalAmount").asDouble(), 0.0001);

        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.CONSOLIDATION_COMPLETED));
        assertEquals(14, count("SELECT COUNT(*) FROM fin_elimination_entry WHERE run_id = ?",
                runId));
        assertTrue(count("SELECT COUNT(*) FROM fin_consolidation_statement WHERE run_id = ?",
                runId) >= 14);

        JsonNode rerun = json(as(post("/api/fin/consolidation/runs"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(consolidationRunBody("2026-11")), 200);
        assertFalse(rerun.path("data").path("runNo").asText()
                .equals(data.path("runNo").asText()));

        JsonNode created = json(as(post("/api/fin/consolidation/internal-transactions"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(internalTransactionBody("2026-11", "ge_demo_parent", "ge_demo_sub_a",
                        "GOODS", 50000, 50000)), 200);
        assertEquals("MATCHED", created.path("data").path("status").asText());
        JsonNode report = json(as(get("/api/fin/consolidation/internal-transactions"
                + "/reconciliation?periodNo=2026-11"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS),
                200);
        assertEquals(3, report.path("data").path("pairCount").asInt());
    }

    private JsonNode statement(JsonNode run, String statement, String caliber) {
        for (JsonNode item : run.path("statements")) {
            if (statement.equals(item.path("statement").asText())
                    && caliber.equals(item.path("caliber").asText())) {
                return item;
            }
        }
        throw new AssertionError("未找到合并报表：" + statement + "/" + caliber);
    }

    private JsonNode line(JsonNode statement, String lineCode) {
        for (JsonNode section : statement.path("sections")) {
            for (JsonNode item : section.path("lines")) {
                if (lineCode.equals(item.path("lineCode").asText())) {
                    return item;
                }
            }
        }
        throw new AssertionError("未找到报表行：" + lineCode);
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
