package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 工单下达：计划订单转工单、BOM 组件展开、下达事件与状态流转。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_order;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomWorkOrderReleaseTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_order";
    private static final String[] PERMS = {"mom:bom:read", "mom:plan:read", "mom:plan:write",
            "mom:plan:run"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void plannedOrderConvertsToReleasedWorkOrder() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.workOrderFromPlanned("plo_demo_002")),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.sourceType").value("MRP"))
                .andExpect(jsonPath("$.data.materialCode").value("SF-CTRL-MOD"))
                .andExpect(jsonPath("$.data.lines.length()").value(3))
                .andExpect(jsonPath("$.data.lines[0].lineType").value("PRODUCT"))
                .andExpect(jsonPath("$.data.lines[1].lineType").value("COMPONENT"))
                .andExpect(jsonPath("$.data.lines[1].requiredQty").value(1720.0))
                .andReturn();
        String orderId = MomTestSupport.readId(created);

        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders/" + orderId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已下达"))
                .andExpect(jsonPath("$.data.releasedAt").isNotEmpty());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/production-orders/" + orderId),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mrpRunId").value("mrp_demo_001"))
                .andExpect(jsonPath("$.data.plannedOrderId").value("plo_demo_002"));
    }

    @Test
    void manualWorkOrderExplodesBomComponentsAndCanBeCancelled() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.manualWorkOrder("mat_demo_fg",
                                        "plant_demo_001", 10, "2026-12-21", "2026-12-22")),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceType").value("MANUAL"))
                .andExpect(jsonPath("$.data.lines.length()").value(4))
                .andExpect(jsonPath("$.data.lines[1].materialCode").value("SF-CTRL-MOD"))
                .andExpect(jsonPath("$.data.lines[1].requiredQty").value(20.0))
                .andExpect(jsonPath("$.data.lines[2].materialCode").value("RM-STEEL-01"))
                .andExpect(jsonPath("$.data.lines[2].requiredQty").value(40.8))
                .andReturn();
        String orderId = MomTestSupport.readId(created);

        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders/" + orderId + "/cancel")
                                .contentType("application/json")
                                .content("{\"reason\":\"计划调整\"}"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }
}
