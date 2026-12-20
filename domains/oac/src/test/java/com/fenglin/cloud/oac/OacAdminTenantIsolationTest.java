package com.fenglin.cloud.oac;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：行政用车、访客、用品、餐补、宿舍、费用与工单只返回当前租户数据，
 * 跨租户按 ID 读取返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_admin_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacAdminTenantIsolationTest {

    private static final String USER = "u_admin_tenant";
    private static final String PERMS = "oac:admin:read";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void vehicleVisitorAndSupplyAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/oac/admin/vehicle-requests"), "tnt_demo", USER, "OA_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.statusCounts.PENDING").value(1))
                .andExpect(jsonPath("$.data.statusCounts.DISPATCHED").value(1))
                .andExpect(jsonPath("$.data.statusCounts.RETURNED").value(1));

        mockMvc.perform(as(get("/api/oac/admin/vehicle-requests"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(as(get("/api/oac/admin/vehicle-requests/vr_demo_001"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/oac/admin/visitors"), "tnt_demo", USER, "OA_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.statusCounts.CHECKED_IN").value(1));
        mockMvc.perform(as(get("/api/oac/admin/visitors/vis_demo_001"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/oac/admin/supply-requests"), "tnt_demo", USER, "OA_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.statusCounts.ISSUED").value(1));
        mockMvc.perform(as(get("/api/oac/admin/supply-requests/sreq_demo_001"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void mealDormExpenseAndTicketAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/oac/admin/meal-orders?date=2026-12-19"), "tnt_demo", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(as(get("/api/oac/admin/meal-orders"), "tnt_second", USER, "OA_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(as(get("/api/oac/admin/meal-orders/mo_demo_001"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/oac/admin/dorm-rooms"), "tnt_demo", USER, "OA_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
        mockMvc.perform(as(get("/api/oac/admin/dorm-assignments"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(as(get("/api/oac/admin/expenses"), "tnt_demo", USER, "OA_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3));
        mockMvc.perform(as(get("/api/oac/admin/expenses/exp_demo_001"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/oac/admin/tickets"), "tnt_demo", USER, "OA_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.statusCounts.COMPLETED").value(1));
        mockMvc.perform(as(get("/api/oac/admin/tickets/tk_demo_001"), "tnt_second", USER,
                        "OA_ADMIN", PERMS))
                .andExpect(status().isNotFound());
    }
}
