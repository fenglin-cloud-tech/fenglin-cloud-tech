package com.fenglin.cloud.mom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：列表只返回当前租户数据，跨租户按 ID 读取返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomTenantIsolationTest {

    private static final String[] PERMS = {"mom:bom:read", "mom:plan:read"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listsAreTenantScoped() throws Exception {
        mockMvc.perform(MomTestSupport.as(get("/api/mom/boms"), "tnt_demo", "u_tenant",
                        "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/boms"), "tnt_second", "u_tenant",
                        "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].materialCode").value("FG-NB-PUMP"));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/materials"), "tnt_second", "u_tenant",
                        "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(MomTestSupport.as(get("/api/mom/mps"), "tnt_demo", "u_tenant",
                        "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void crossTenantReadByIdIsNotFound() throws Exception {
        mockMvc.perform(MomTestSupport.as(get("/api/mom/boms/bom_demo_fg_v1"), "tnt_second",
                        "u_tenant", "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/mps/mps_demo_001"), "tnt_second",
                        "u_tenant", "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/mrp/runs/mrp_demo_001"), "tnt_second",
                        "u_tenant", "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(MomTestSupport.as(get("/api/mom/production-orders"), "tnt_second",
                        "u_tenant", "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }
}
