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
 * 跨租户隔离：工单、服务合同、经销商、渠道订单与库存上报只返回当前租户数据，
 * 跨租户按 ID 读取返回 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_service_channel_tenant;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmServiceChannelTenantIsolationTest {

    private static final String USER = "u_service_channel_tenant";
    private static final String[] PERMS = {"crm:service:read", "crm:channel:read"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void serviceRequestsAndContractsAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/crm/service-requests"), "tnt_demo", USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(7))
                .andExpect(jsonPath("$.data.statusCounts.NEW").value(1))
                .andExpect(jsonPath("$.data.statusCounts.CLOSED").value(1))
                .andExpect(jsonPath("$.data.statusCounts.CANCELLED").value(1));

        mockMvc.perform(as(get("/api/crm/service-requests"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].requestNo").value("SR-2026-0001"));

        mockMvc.perform(as(get("/api/crm/service-requests/sr_demo_001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/service-contracts"), "tnt_demo", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
        mockMvc.perform(as(get("/api/crm/service-contracts/sc_second_001"), "tnt_demo", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void dealersOrdersAndInventoryAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/crm/channel/dealers"), "tnt_demo", USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.statusCounts.PENDING").value(1))
                .andExpect(jsonPath("$.data.statusCounts.SUSPENDED").value(1));

        mockMvc.perform(as(get("/api/crm/channel/dealers"), "tnt_second", USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(as(get("/api/crm/channel/dealers/dl_demo_001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/channel/orders"), "tnt_demo", USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));
        mockMvc.perform(as(get("/api/crm/channel/orders"), "tnt_second", USER, "SALES_MANAGER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(as(get("/api/crm/channel/orders/co_demo_001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/channel/inventory-reports?dealerId=dl_demo_001"),
                        "tnt_second", USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/channel/dealers/dl_second_001/portal"), "tnt_demo", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());
    }
}
