package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MOM-V01 权限与租户隔离：成本只读、成本运行分离；跨租户读取标准成本返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_cost_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomCostPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void costReadAndRunAreSeparated() throws Exception {
        mockMvc.perform(MomTestSupport.as(get("/api/mom/cost/standards"), "tnt_demo",
                        "u_cost_read", "COST_ACCOUNTANT", "mom:cost:read"))
                .andExpect(status().isOk());

        mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/standards")
                                .contentType("application/json")
                                .content("""
                                        {"materialId":"mat_demo_steel","plantId":"plant_demo_001",
                                         "period":"2026-12",
                                         "lines":[{"element":"MATERIAL","quantity":1,"rate":50}]}
                                        """),
                        "tnt_demo", "u_cost_read", "COST_ACCOUNTANT", "mom:cost:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/run")
                                .contentType("application/json")
                                .content("{\"period\":\"2026-12\"}"),
                        "tnt_demo", "u_cost_read", "COST_ACCOUNTANT", "mom:cost:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/cost/runs"), "tnt_demo",
                        "u_cost_run", "COST_ACCOUNTANT", "mom:cost:run"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/cost/collections"), "tnt_demo",
                        "u_cost_read2", "COST_ACCOUNTANT", "mom:cost:read"))
                .andExpect(status().isOk());
    }

    @Test
    void missingTenantIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/mom/cost/standards").header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "mom:cost:read"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossTenantStandardIsNotFound() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/cost/standards")
                                .contentType("application/json")
                                .content("""
                                        {"materialId":"mat_demo_steel","plantId":"plant_demo_001",
                                         "period":"2026-12",
                                         "lines":[{"element":"MATERIAL","quantity":1,"rate":50}]}
                                        """),
                        "tnt_demo", "u_cost_owner", "COST_ACCOUNTANT", "mom:cost:run"))
                .andExpect(status().isOk())
                .andReturn();
        String standardId = MomTestSupport.readId(created);

        mockMvc.perform(MomTestSupport.as(get("/api/mom/cost/standards/" + standardId),
                        "tnt_second", "u_cost_other", "COST_ACCOUNTANT", "mom:cost:read"))
                .andExpect(status().isNotFound());
    }
}
