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

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.paymentBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.planBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.planItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 资金与银企：资金计划审批 → 付款指令 → 银企直联执行 → 账户余额与头寸；
 * 失败退票、资金归集与票据状态变更。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_treasury_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinTreasuryFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void planApprovalPaymentExecutionAndPosition() throws Exception {
        String items = planItem("INFLOW", "SALES_COLLECTION", "2026-12-25", 300000)
                + "," + planItem("OUTFLOW", "SUPPLIER_PAYMENT", "2026-12-28", 100000);
        JsonNode plan = json(as(post("/api/fin/treasury/plans"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(planBody("MONTHLY", "2026-12", items)), 200);
        String planId = plan.path("data").path("id").asText();
        assertEquals("DRAFT", plan.path("data").path("status").asText());
        assertEquals(300000.0, plan.path("data").path("inflowTotal").asDouble(), 0.0001);
        assertEquals(100000.0, plan.path("data").path("outflowTotal").asDouble(), 0.0001);
        assertEquals(200000.0, plan.path("data").path("netAmount").asDouble(), 0.0001);

        mockMvc.perform(as(post("/api/fin/treasury/plans/" + planId + "/approve"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        json(as(post("/api/fin/treasury/plans/" + planId + "/submit"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        json(as(post("/api/fin/treasury/plans/" + planId + "/approve"), "tnt_demo", MANAGER,
                ALL_PERMISSIONS), 200);

        BigDecimal balanceBefore = jdbc.queryForObject("SELECT current_balance FROM"
                + " fin_bank_account WHERE tenant_id = 'tnt_demo' AND id = 'ba_demo_001'",
                BigDecimal.class);
        JsonNode payment = json(as(post("/api/fin/treasury/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("ba_demo_001", planId, "神州差旅服务有限公司", 100000)), 200);
        String instructionId = payment.path("data").path("id").asText();
        assertTrue(payment.path("data").path("instructionNo").asText().startsWith("PAY-"));
        assertEquals("DRAFT", payment.path("data").path("status").asText());

        JsonNode executed = json(as(post("/api/fin/treasury/payments/" + instructionId + "/execute"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("EXECUTED", executed.path("data").path("status").asText());
        assertFalse(executed.path("data").path("bankRef").asText().isBlank());
        assertTrue(executed.path("data").path("bankMessage").asText()
                .contains("<PaymentResult>"));
        BigDecimal balanceAfter = jdbc.queryForObject("SELECT current_balance FROM"
                + " fin_bank_account WHERE tenant_id = 'tnt_demo' AND id = 'ba_demo_001'",
                BigDecimal.class);
        assertEquals(balanceBefore.subtract(new BigDecimal("100000.0000"))
                .doubleValue(), balanceAfter.doubleValue(), 0.0001);
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.TREASURY_PAYMENT_EXECUTED));

        JsonNode repeated = json(as(post("/api/fin/treasury/payments/" + instructionId
                + "/execute"), "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("EXECUTED", repeated.path("data").path("status").asText());
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                FinTopics.TREASURY_PAYMENT_EXECUTED));
        BigDecimal balanceRepeated = jdbc.queryForObject("SELECT current_balance FROM"
                + " fin_bank_account WHERE tenant_id = 'tnt_demo' AND id = 'ba_demo_001'",
                BigDecimal.class);
        assertEquals(balanceAfter.doubleValue(), balanceRepeated.doubleValue(), 0.0001);

        BigDecimal accountTotal = jdbc.queryForObject("SELECT COALESCE(SUM(current_balance), 0)"
                + " FROM fin_bank_account WHERE tenant_id = 'tnt_demo' AND status = 'ACTIVE'",
                BigDecimal.class);
        JsonNode position = json(as(get("/api/fin/treasury/positions?asOfDate=2026-12-18"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(accountTotal.doubleValue(),
                position.path("data").path("totalBalance").asDouble(), 0.0001);
        assertEquals(300000.0, position.path("data").path("plannedInflow").asDouble(), 0.0001);
        assertEquals(100000.0, position.path("data").path("plannedOutflow").asDouble(), 0.0001);
        assertEquals(accountTotal.doubleValue() + 200000,
                position.path("data").path("projectedBalance").asDouble(), 0.0001);
    }

    @Test
    void failedTransferKeepsBalanceAndSweepAndBillsWork() throws Exception {
        BigDecimal balanceBefore = jdbc.queryForObject("SELECT current_balance FROM"
                + " fin_bank_account WHERE tenant_id = 'tnt_demo' AND id = 'ba_demo_002'",
                BigDecimal.class);
        JsonNode payment = json(as(post("/api/fin/treasury/payments"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody("ba_demo_002", null, "失败供应商", 1000)), 200);
        JsonNode failed = json(as(post("/api/fin/treasury/payments/"
                        + payment.path("data").path("id").asText() + "/execute"), "tnt_demo",
                MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("FAILED", failed.path("data").path("status").asText());
        assertTrue(failed.path("data").path("failReason").asText().contains("退票"));
        BigDecimal balanceAfter = jdbc.queryForObject("SELECT current_balance FROM"
                + " fin_bank_account WHERE tenant_id = 'tnt_demo' AND id = 'ba_demo_002'",
                BigDecimal.class);
        assertEquals(balanceBefore.doubleValue(), balanceAfter.doubleValue(), 0.0001);

        BigDecimal memberBalance = jdbc.queryForObject("""
                SELECT COALESCE(SUM(current_balance), 0) FROM fin_bank_account
                WHERE tenant_id = 'tnt_demo' AND id IN ('ba_demo_002', 'ba_demo_003')
                """, BigDecimal.class);
        JsonNode sweep = json(as(post("/api/fin/treasury/pools/cp_demo_001/sweep"), "tnt_demo",
                MANAGER, ALL_PERMISSIONS), 200);
        assertEquals(2, sweep.path("data").path("sweptCount").asInt());
        assertEquals(memberBalance.subtract(new BigDecimal("400000.0000")).doubleValue(),
                sweep.path("data").path("sweptAmount").asDouble(), 0.0001);
        assertEquals(2, count("SELECT COUNT(*) FROM fin_cash_sweep WHERE pool_id = 'cp_demo_001'"));

        JsonNode bill = json(as(post("/api/fin/treasury/bills"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"billNo":"BA-TEST-0001","billType":"BANK_ACCEPTANCE","direction":"RECEIVED",
                         "drawer":"测试客户","amount":200000,"currency":"CNY",
                         "issueDate":"2026-12-10","dueDate":"2027-03-10","accountId":"ba_demo_001",
                         "remark":"集成测试票据"}
                        """), 200);
        assertEquals("IN_HOUSE", bill.path("data").path("status").asText());
        JsonNode discounted = json(as(put("/api/fin/treasury/bills/"
                        + bill.path("data").path("id").asText() + "/status"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DISCOUNTED\",\"remark\":\"已贴现\"}"), 200);
        assertEquals("DISCOUNTED", discounted.path("data").path("status").asText());
        JsonNode bills = json(as(get("/api/fin/treasury/bills"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        assertEquals(3, bills.path("data").path("total").asInt());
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
