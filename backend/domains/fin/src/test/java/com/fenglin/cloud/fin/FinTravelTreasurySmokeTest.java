package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;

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
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.bookingBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.consolidationRunBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.internalTransactionBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.paymentBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.planBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.planItem;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.travelRequestBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 端到端冒烟：
 * 1）出差申请 → 审批 → 预订 → 月度对账回写待报销单；
 * 2）资金计划 → 付款执行 → 头寸；
 * 3）内部交易 → 往来对账 → 抵消 → 合并报表。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_travel_treasury_smoke;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinTravelTreasurySmokeTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void travelToExpenseTreasuryToPositionAndInternalEliminationToStatements() throws Exception {
        // 1. 出差申请 → 审批 → 预订 → 对账回写
        JsonNode request = json(as(post("/api/fin/travel/requests"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(travelRequestBody("北京", "T1", "2026-12-22", "2026-12-23", "P6")), 200);
        String requestId = request.path("data").path("id").asText();
        json(as(post("/api/fin/travel/requests/" + requestId + "/submit"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        json(as(post("/api/fin/travel/requests/" + requestId + "/approve"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS), 200);
        JsonNode booking = json(as(post("/api/fin/travel/bookings"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(bookingBody(requestId, "FLIGHT", "SUP-AIR-01", "北京", "P6", 1)), 200);
        assertEquals("BOOKED", booking.path("data").path("status").asText());
        JsonNode statement = json(as(post("/api/fin/travel/statements/generate"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"periodNo\":\"" + YearMonth.now() + "\",\"remark\":\"冒烟对账\"}"), 200);
        String statementId = statement.path("data").path("id").asText();
        JsonNode confirmed = json(as(post("/api/fin/travel/statements/" + statementId + "/confirm"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("CONFIRMED", confirmed.path("data").path("status").asText());
        assertTrue(confirmed.path("data").path("pendingClaimCount").asInt() >= 1);
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.TRAVEL_APPROVED));

        // 2. 资金计划 → 付款执行 → 头寸
        String items = planItem("INFLOW", "SALES_COLLECTION", "2026-12-26", 500000)
                + "," + planItem("OUTFLOW", "SUPPLIER_PAYMENT", "2026-12-27", 300000);
        JsonNode plan = json(as(post("/api/fin/treasury/plans"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(planBody("MONTHLY", "2026-12", items)), 200);
        String planId = plan.path("data").path("id").asText();
        json(as(post("/api/fin/treasury/plans/" + planId + "/submit"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        json(as(post("/api/fin/treasury/plans/" + planId + "/approve"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS), 200);
        JsonNode payment = json(as(post("/api/fin/treasury/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("ba_demo_001", planId, "神州差旅服务有限公司", 120000)), 200);
        JsonNode executed = json(as(post("/api/fin/treasury/payments/"
                        + payment.path("data").path("id").asText() + "/execute"), "tnt_demo",
                MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("EXECUTED", executed.path("data").path("status").asText());
        BigDecimal accountTotal = jdbc.queryForObject("SELECT COALESCE(SUM(current_balance), 0)"
                + " FROM fin_bank_account WHERE tenant_id = 'tnt_demo' AND status = 'ACTIVE'",
                BigDecimal.class);
        JsonNode position = json(as(get("/api/fin/treasury/positions?asOfDate=2026-12-18"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(accountTotal.doubleValue(),
                position.path("data").path("totalBalance").asDouble(), 0.0001);
        assertEquals(accountTotal.doubleValue() + 200000,
                position.path("data").path("projectedBalance").asDouble(), 0.0001);
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.TREASURY_PAYMENT_EXECUTED));

        // 3. 内部交易 → 往来对账 → 抵消 → 合并报表
        JsonNode transaction = json(as(post("/api/fin/consolidation/internal-transactions"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(internalTransactionBody("2026-11", "ge_demo_parent", "ge_demo_sub_b",
                        "GOODS", 60000, 60000)), 200);
        assertEquals("MATCHED", transaction.path("data").path("status").asText());
        JsonNode reconciliation = json(as(post("/api/fin/consolidation/internal-transactions"
                + "/reconcile?periodNo=2026-11"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertTrue(reconciliation.path("data").path("matchedCount").asInt() >= 2);
        JsonNode run = json(as(post("/api/fin/consolidation/runs"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(consolidationRunBody("2026-11")), 200);
        assertEquals("COMPLETED", run.path("data").path("status").asText());
        assertTrue(run.path("data").path("balanced").asBoolean());
        assertTrue(run.path("data").path("eliminationCount").asInt() > 8);
        assertTrue(run.path("data").path("statements").size() >= 6);
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.CONSOLIDATION_COMPLETED));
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
