package com.fenglin.cloud.mom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MOM-V01 成本结算：跨期在制滚动、完工结转、价差/量差与 Outbox 事件。
 *
 * <p>2026-11 只归集不完工 → 期末在制 43,950；2026-12 继续归集并全部完工 →
 * 期初 43,950 + 本期 18,600 = 62,550 全部结转，与标准成本 65,000 的差异 -2,450。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_cost_settlement;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomCostSettlementTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_cost_accountant";
    private static final String[] PERMS = MomTestSupport.ALL_PERMISSIONS.split(",");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void crossPeriodWipRollForwardAndVarianceAnalysis() throws Exception {
        createAndReleaseStandard();

        // 1. 2026-11 归集：料 36,000 / 工 6,300 / 费 1,650，本期不完工
        collect("MATERIAL", "SCM_ISSUE", "ISS-11-1", "mat_demo_steel", 3000, 12, 36000, "2026-11");
        collect("LABOR", "PAYROLL", "PAY-11", null, 300, 21, 6300, "2026-11");
        collect("OVERHEAD", "OVERHEAD", "OVH-11", null, 150, 11, 1650, "2026-11");
        JsonNode november = run("2026-11", 0);
        assertEquals("COMPLETED", november.path("status").asText());
        JsonNode novOrder = november.path("settlements").get(0);
        assertEquals("WIP", novOrder.path("status").asText());
        assertDecimal("43950.0000", novOrder.path("closingWip"));
        assertDecimal("0.0000", novOrder.path("transferredCost"));
        assertDecimal("0.0000", novOrder.path("varianceTotal"));

        // 2. 2026-12 继续归集：料 13,000 / 工 4,400 / 费 1,200，全部完工 50 台
        collect("MATERIAL", "SCM_ISSUE", "ISS-12-1", "mat_demo_steel", 1000, 13, 13000, "2026-12");
        collect("LABOR", "PAYROLL", "PAY-12", null, 200, 22, 4400, "2026-12");
        collect("OVERHEAD", "OVERHEAD", "OVH-12", null, 100, 12, 1200, "2026-12");
        JsonNode december = run("2026-12", 50);
        assertEquals("COMPLETED", december.path("status").asText());
        assertDecimal("62550.0000", december.path("totalActual"));
        assertDecimal("65000.0000", december.path("totalStandard"));
        assertDecimal("-2450.0000", december.path("totalVariance"));
        assertDecimal("62550.0000", december.path("totalTransferred"));
        assertDecimal("0.0000", december.path("totalClosingWip"));
        JsonNode decOrder = december.path("settlements").get(0);
        assertEquals("SETTLED", decOrder.path("status").asText());
        assertDecimal("43950.0000", decOrder.path("openingWip"));
        assertDecimal("18600.0000", decOrder.path("actualTotal"));
        assertDecimal("62550.0000", decOrder.path("transferredCost"));
        assertDecimal("1251.0000", decOrder.path("unitCost"));

        // 3. 差异：材料价差 9,000 / 量差 -10,000；人工工资率 700；制造费用耗费 350 / 产量 -2,500
        MvcResult varianceResult = mockMvc.perform(MomTestSupport.as(
                        get("/api/mom/cost/orders/wo_demo_002/variance?period=2026-12"),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.varianceTotal").value(-2450.0))
                .andReturn();
        JsonNode variances = MAPPER.readTree(varianceResult.getResponse().getContentAsString())
                .path("data").path("variances");
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        for (JsonNode item : variances) {
            amounts.put(item.path("element").asText() + ":" + item.path("varianceType").asText(),
                    item.path("amount").decimalValue());
        }
        assertEquals(6, amounts.size());
        assertDecimal("9000", amounts.get("MATERIAL:PRICE"));
        assertDecimal("-10000", amounts.get("MATERIAL:QUANTITY"));
        assertDecimal("700", amounts.get("LABOR:RATE"));
        assertDecimal("0", amounts.get("LABOR:EFFICIENCY"));
        assertDecimal("350", amounts.get("OVERHEAD:SPENDING"));
        assertDecimal("-2500", amounts.get("OVERHEAD:VOLUME"));

        // 4. 跨期在制：11 月期末 = 12 月期初，12 月期末为 0
        MvcResult balances = mockMvc.perform(MomTestSupport.as(
                        get("/api/mom/cost/wip-balances?orderId=wo_demo_002"),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        JsonNode rows = MAPPER.readTree(balances.getResponse().getContentAsString()).path("data");
        assertEquals("2026-12", rows.get(0).path("period").asText());
        assertDecimal("43950.0000", rows.get(0).path("openingWip"));
        assertDecimal("0.0000", rows.get(0).path("closingWip"));
        assertEquals("2026-11", rows.get(1).path("period").asText());
        assertDecimal("43950.0000", rows.get(1).path("closingWip"));

        // 5. Outbox：6 条归集 + 1 条结算 + 1 条差异
        assertEquals(6, outboxCount("fl.mom.cost.collected.v1"));
        assertEquals(1, outboxCount("fl.mom.cost.settled.v1"));
        assertEquals(1, outboxCount("fl.mom.cost.variance.raised.v1"));

        // 6. 幂等：重复归集与重复结算被拒绝
        mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/collect")
                                .contentType("application/json")
                                .content(collectBody("MATERIAL", "SCM_ISSUE", "ISS-12-1",
                                        "mat_demo_steel", 1000, 13, 13000, "2026-12")),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isConflict());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/run").contentType("application/json")
                                .content("""
                                        {"period":"2026-12","plantId":"plant_demo_001",
                                         "orders":[{"orderId":"wo_demo_002","completedQty":50}]}
                                        """),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isConflict());
    }

    private void createAndReleaseStandard() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/standards")
                                .contentType("application/json")
                                .content("""
                                        {"materialId":"mat_demo_fg","plantId":"plant_demo_001",
                                         "period":"2026-12","currency":"CNY",
                                         "description":"结算测试标准成本",
                                         "lines":[
                                           {"element":"MATERIAL","quantity":100,"rate":10,
                                            "amount":1000},
                                           {"element":"LABOR","quantity":10,"rate":20,
                                            "amount":200},
                                           {"element":"OVERHEAD","quantity":10,"rate":10,
                                            "amount":100}]}
                                        """),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCost").value(1300.0))
                .andReturn();
        mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/standards/"
                                + MomTestSupport.readId(created) + "/release"),
                        TENANT, USER, "COST_MANAGER", PERMS))
                .andExpect(status().isOk());
    }

    private void collect(String element, String sourceType, String sourceRef, String componentId,
                         double quantity, double rate, double amount, String period)
            throws Exception {
        mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/collect")
                                .contentType("application/json")
                                .content(collectBody(element, sourceType, sourceRef, componentId,
                                        quantity, rate, amount, period)),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value(amount));
    }

    private JsonNode run(String period, double completedQty) throws Exception {
        MvcResult result = mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/run")
                                .contentType("application/json")
                                .content("""
                                        {"period":"%s","plantId":"plant_demo_001",
                                         "orders":[{"orderId":"wo_demo_002","completedQty":%s}],
                                         "remark":"集成测试成本结算"}
                                        """.formatted(period, completedQty)),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private static String collectBody(String element, String sourceType, String sourceRef,
                                      String componentId, double quantity, double rate,
                                      double amount, String period) {
        return """
                {"orderId":"wo_demo_002","element":"%s","sourceType":"%s","sourceRef":"%s",
                 "componentMaterialId":%s,"quantity":%s,"rate":%s,"amount":%s,"period":"%s",
                 "remark":"集成测试成本归集"}
                """.formatted(element, sourceType, sourceRef,
                componentId == null ? "null" : '"' + componentId + '"', quantity, rate, amount,
                period);
    }

    private int outboxCount(String topic) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return count == null ? 0 : count;
    }

    private static void assertDecimal(String expected, JsonNode actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual.decimalValue()),
                "期望 " + expected + "，实际 " + actual.asText());
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "期望 " + expected + "，实际 " + actual);
    }
}
