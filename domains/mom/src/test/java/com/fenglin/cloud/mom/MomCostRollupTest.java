package com.fenglin.cloud.mom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MOM-V01 成本卷积与成本还原：原材料标准成本 → 半成品逐层卷积 → 成品卷积 → 还原为原始成本要素。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_cost_rollup;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomCostRollupTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_cost_engineer";
    private static final String[] PERMS = MomTestSupport.ALL_PERMISSIONS.split(",");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rollupMultiLevelBomAndRestoreToOriginalElements() throws Exception {
        // 1. 原材料标准成本：钢板 50/张、芯片 80/片、包装箱 20/个
        createAndRelease("mat_demo_steel", materialLine(1, 50));
        createAndRelease("mat_demo_chip", materialLine(1, 80));
        createAndRelease("mat_demo_box", materialLine(1, 20));

        // 2. 半成品卷积：芯片 8 + 包装箱 1 = 660 材料；工艺 0.555h → 人工 33.30、制造费用 22.20
        JsonNode semi = rollup("mat_demo_sf");
        assertEquals(0, new BigDecimal("715.5000").compareTo(semi.path("totalCost").decimalValue()));
        assertEquals(0, new BigDecimal("660.0000").compareTo(
                semi.path("materialCost").decimalValue()));
        assertEquals(0, new BigDecimal("33.3000").compareTo(semi.path("laborCost").decimalValue()));
        assertEquals(0, new BigDecimal("22.2000").compareTo(
                semi.path("overheadCost").decimalValue()));
        release(semi.path("id").asText());

        // 3. 成品卷积：半成品 2 + 钢板 4.08（含 2% 损耗）+ 包装箱 1 = 1655 材料；
        //    工艺 1.05h → 人工 63.00、制造费用 42.00
        JsonNode finished = rollup("mat_demo_fg");
        assertEquals(0, new BigDecimal("1760.0000").compareTo(
                finished.path("totalCost").decimalValue()));
        assertEquals(0, new BigDecimal("1655.0000").compareTo(
                finished.path("materialCost").decimalValue()));
        assertEquals(0, new BigDecimal("63.0000").compareTo(
                finished.path("laborCost").decimalValue()));
        assertEquals(0, new BigDecimal("42.0000").compareTo(
                finished.path("overheadCost").decimalValue()));
        release(finished.path("id").asText());

        // 4. 成本还原：50 台成品 88,000 元，还原为原材料 77,200 / 人工 6,480 / 制造费用 4,320
        MvcResult restored = mockMvc.perform(MomTestSupport.as(
                        get("/api/mom/cost/orders/wo_demo_002/restoration?period=2026-12"),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(50.0))
                .andExpect(jsonPath("$.data.unitCost").value(1760.0))
                .andReturn();
        JsonNode body = MAPPER.readTree(restored.getResponse().getContentAsString()).path("data");
        assertEquals(0, new BigDecimal("88000.0000").compareTo(
                body.path("totalCost").decimalValue()));
        assertEquals(0, new BigDecimal("77200.0000").compareTo(
                body.path("materialCost").decimalValue()));
        assertEquals(0, new BigDecimal("6480.0000").compareTo(
                body.path("laborCost").decimalValue()));
        assertEquals(0, new BigDecimal("4320.0000").compareTo(
                body.path("overheadCost").decimalValue()));
        assertTrue(body.path("lines").size() >= 6, "还原明细应包含逐层成本要素");
        boolean hasRawChip = false;
        for (JsonNode line : body.path("lines")) {
            if ("mat_demo_chip".equals(line.path("materialId").asText())) {
                hasRawChip = true;
                assertEquals("MATERIAL", line.path("element").asText());
            }
        }
        assertTrue(hasRawChip, "芯片应作为原始材料出现在还原明细");
    }

    private JsonNode createAndRelease(String materialId, String lines) throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/standards")
                                .contentType("application/json")
                                .content(standardBody(materialId, lines)),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String standardId = MomTestSupport.readId(created);
        release(standardId);
        return MAPPER.readTree(created.getResponse().getContentAsString()).path("data");
    }

    private void release(String standardId) throws Exception {
        mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/standards/" + standardId
                                + "/release"), TENANT, USER, "COST_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));
    }

    private JsonNode rollup(String materialId) throws Exception {
        MvcResult result = mockMvc.perform(MomTestSupport.as(
                                post("/api/mom/cost/standards/rollup").contentType("application/json")
                                        .content("""
                                                {"materialId":"%s","plantId":"plant_demo_001",
                                                 "period":"2026-12","laborRate":60,"overheadRate":40,
                                                 "description":"集成测试成本卷积"}
                                                """.formatted(materialId)),
                        TENANT, USER, "COST_ACCOUNTANT", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("ROLLUP"))
                .andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private static String standardBody(String materialId, String lines) {
        return """
                {"materialId":"%s","plantId":"plant_demo_001","period":"2026-12","currency":"CNY",
                 "description":"集成测试原材料标准成本","lines":[%s]}
                """.formatted(materialId, lines);
    }

    private static String materialLine(double quantity, double rate) {
        return """
                {"element":"MATERIAL","quantity":%s,"rate":%s,"amount":%s}
                """.formatted(quantity, rate, quantity * rate);
    }
}
