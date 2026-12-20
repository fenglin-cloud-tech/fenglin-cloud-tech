package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：列表只返回当前租户数据，跨租户按 ID 读取返回 404；
 * 客户编码唯一性按租户维度生效。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmTenantIsolationTest {

    private static final String USER = "u_crm_tenant";
    private static final String[] PERMS = {"crm:account:read", "crm:account:write",
            "crm:opportunity:read", "crm:quote:read", "crm:contract:read"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void queriesAndDetailsAreTenantScoped() throws Exception {
        mockMvc.perform(as(get("/api/crm/accounts?keyword=ACC-2026-0001"), "tnt_demo", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("华东智造集团有限公司"));

        mockMvc.perform(as(get("/api/crm/accounts?keyword=ACC-2026-0001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("制造基地装备集团有限公司"));

        mockMvc.perform(as(get("/api/crm/accounts/acc_demo_001/360"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/quotes/quote_demo_003"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/contracts/ctr_demo_002"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/crm/opportunities"), "tnt_second", USER, "SALES_MANAGER",
                        "crm:opportunity:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void accountCodeIsUniquePerTenant() throws Exception {
        mockMvc.perform(as(post("/api/crm/accounts").contentType("application/json")
                                .content(CrmTestSupport.accountBody("ACC-CROSS-0001", "跨租户客户 A",
                                        "B", null)),
                        "tnt_demo", USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/accounts").contentType("application/json")
                                .content(CrmTestSupport.accountBody("ACC-CROSS-0001", "跨租户客户 B",
                                        "B", null)),
                        "tnt_second", USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/accounts").contentType("application/json")
                                .content(CrmTestSupport.accountBody("ACC-CROSS-0001", "同租户重复客户",
                                        "B", null)),
                        "tnt_demo", USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(get("/api/crm/accounts?keyword=ACC-CROSS-0001"), "tnt_second", USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("跨租户客户 B"));
    }
}
