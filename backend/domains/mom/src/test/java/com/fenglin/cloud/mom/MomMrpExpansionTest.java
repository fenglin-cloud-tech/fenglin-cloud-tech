package com.fenglin.cloud.mom;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MRP 展开与净需求：低层码逐层展开、库存/在途抵扣、计划订单类型与到料日期。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_mrp;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomMrpExpansionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_mrp";
    private static final String[] PERMS = {"mom:bom:read", "mom:plan:read", "mom:plan:write",
            "mom:plan:run"};

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void mrpExpandsTwoLevelsAndNetsInventoryAndInTransit() throws Exception {
        MvcResult mps = mockMvc.perform(MomTestSupport.as(post("/api/mom/mps")
                                .contentType("application/json")
                                .content(MomTestSupport.mpsBody("MRP 测试计划", "plant_demo_001",
                                        "mat_demo_fg", "2026-12-28", 10)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String mpsId = MomTestSupport.readId(mps);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/mps/" + mpsId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        MvcResult run = mockMvc.perform(MomTestSupport.as(post("/api/mom/mrp/runs")
                                .contentType("application/json")
                                .content(MomTestSupport.mrpBody(mpsId)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.run.demandCount").value(5))
                .andExpect(jsonPath("$.data.run.plannedOrderCount").value(3))
                .andReturn();

        JsonNode data = objectMapper.readTree(run.getResponse().getContentAsString()).path("data");
        Map<String, JsonNode> demands = index(data.path("demands"), "materialCode");
        Map<String, JsonNode> orders = index(data.path("plannedOrders"), "materialCode");

        assertDemand(demands.get("FG-CTRL-CAB"), 0, "10.0000", "10.0000");
        assertDemand(demands.get("SF-CTRL-MOD"), 1, "20.0000", "15.0000");
        assertDemand(demands.get("RM-STEEL-01"), 1, "40.8000", "0.0000");
        assertDemand(demands.get("RM-CHIP-01"), 2, "120.0000", "0.0000");
        // 包装箱同时出现在成品 BOM（第 1 层）与半成品 BOM（第 2 层），按低层码在第 2 层汇总
        assertDemand(demands.get("PK-BOX-01"), 2, "25.0000", "27.0000");

        assertNotNull(orders.get("FG-CTRL-CAB"));
        assertEquals("MAKE", orders.get("FG-CTRL-CAB").path("orderType").asText());
        assertEquals(0, new BigDecimal("10.0000")
                .compareTo(orders.get("FG-CTRL-CAB").path("quantity").decimalValue()));
        assertEquals("MAKE", orders.get("SF-CTRL-MOD").path("orderType").asText());
        assertEquals(0, new BigDecimal("15.0000")
                .compareTo(orders.get("SF-CTRL-MOD").path("quantity").decimalValue()));
        assertEquals("BUY", orders.get("PK-BOX-01").path("orderType").asText());
        assertEquals(0, new BigDecimal("27.0000")
                .compareTo(orders.get("PK-BOX-01").path("quantity").decimalValue()));
        assertTrue(!orders.containsKey("RM-STEEL-01"), "钢板库存与在途已覆盖毛需求，不应产生计划订单");
        assertTrue(!orders.containsKey("RM-CHIP-01"), "芯片库存已覆盖毛需求，不应产生计划订单");
    }

    @Test
    void mrpRequiresReleasedMps() throws Exception {
        MvcResult mps = mockMvc.perform(MomTestSupport.as(post("/api/mom/mps")
                                .contentType("application/json")
                                .content(MomTestSupport.mpsBody("未发布计划", "plant_demo_001",
                                        "mat_demo_fg", "2026-12-28", 5)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String mpsId = MomTestSupport.readId(mps);
        mockMvc.perform(MomTestSupport.as(post("/api/mom/mrp/runs")
                                .contentType("application/json")
                                .content(MomTestSupport.mrpBody(mpsId)),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isConflict());
    }

    @Test
    void seededMrpRunExposesNetRequirements() throws Exception {
        mockMvc.perform(MomTestSupport.as(
                                MockMvcRequestBuilders
                                        .get("/api/mom/mrp/runs/mrp_demo_001"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.demands.length()").value(5))
                .andExpect(jsonPath("$.data.plannedOrders.length()").value(5))
                .andExpect(jsonPath("$.data.demands[1].materialCode").value("RM-STEEL-01"))
                .andExpect(jsonPath("$.data.demands[1].netRequirement").value(308.0));
    }

    private void assertDemand(JsonNode demand, int level, String gross, String net) {
        assertNotNull(demand, "缺少需求行");
        assertEquals(level, demand.path("level").asInt(), demand.path("materialCode").asText());
        assertEquals(0, new BigDecimal(gross).compareTo(demand.path("grossRequirement").decimalValue()),
                "毛需求 " + demand.path("materialCode").asText());
        assertEquals(0, new BigDecimal(net).compareTo(demand.path("netRequirement").decimalValue()),
                "净需求 " + demand.path("materialCode").asText());
    }

    private Map<String, JsonNode> index(JsonNode array, String field) {
        Map<String, JsonNode> map = new HashMap<>();
        array.forEach(node -> map.put(node.path(field).asText(), node));
        return map;
    }
}
