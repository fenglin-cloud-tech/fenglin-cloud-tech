package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：订单、会员、活动与优惠券列表只返回当前租户数据，跨租户按 ID 读取返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_member_tenant;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOrderMemberTenantIsolationTest {

    private static final String USER = "u_order_member_tenant";
    private static final String[] PERMS = {"crm:order:read", "crm:member:read",
            "crm:campaign:read"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void ordersAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/crm/orders"), "tnt_demo", USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(7))
                .andExpect(jsonPath("$.data.statusCounts.CLOSED").value(1))
                .andExpect(jsonPath("$.data.statusCounts.CANCELLED").value(1));

        mockMvc.perform(as(get("/api/crm/orders"), "tnt_second", USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items[0].orderNo").value("SO-2026-0103"));

        mockMvc.perform(as(get("/api/crm/orders/so_demo_001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void membersCampaignsAndCouponsAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/crm/members"), "tnt_second", USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items[0].name").value("周洁"));

        mockMvc.perform(as(get("/api/crm/members/mem_demo_001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/campaigns"), "tnt_second", USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.statusCounts.LAUNCHED").value(1));

        mockMvc.perform(as(get("/api/crm/campaigns/camp_demo_001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/coupons?keyword=CP-2026-0001"), "tnt_demo", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("新客立减券"));

        mockMvc.perform(as(get("/api/crm/coupons?keyword=CP-2026-0001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("制造基地专享券"));
    }
}
