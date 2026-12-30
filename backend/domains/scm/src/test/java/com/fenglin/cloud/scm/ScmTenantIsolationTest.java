package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：列表只返回当前租户数据，跨租户按 ID 读取返回 404；
 * 供应商编码唯一性按租户维度生效。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void supplierAndStockQueriesAreTenantScoped() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/suppliers?keyword=SUP-2026-0001"),
                        "tnt_demo", "u_tenant", "PROCUREMENT_MANAGER", "scm:supplier:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("华东精工材料有限公司"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/suppliers?keyword=SUP-2026-0001"),
                        "tnt_second", "u_tenant", "PROCUREMENT_MANAGER", "scm:supplier:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("制造基地原料供应商"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/suppliers/sup_demo_001"),
                        "tnt_second", "u_tenant", "PROCUREMENT_MANAGER", "scm:supplier:read"))
                .andExpect(status().isNotFound());

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/stocks"), "tnt_second", "u_tenant",
                        "WAREHOUSE_KEEPER", "scm:inventory:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/orders"), "tnt_second", "u_tenant",
                        "PROCUREMENT_MANAGER", "scm:purchase:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/orders/po_demo_001"), "tnt_second",
                        "u_tenant", "PROCUREMENT_MANAGER", "scm:purchase:read"))
                .andExpect(status().isNotFound());
    }

    @Test
    void supplierCodeUniqueIsScopedPerTenant() throws Exception {
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers")
                                .contentType("application/json")
                                .content(ScmTestSupport.supplierBody("SUP-CROSS-0001",
                                        "跨租户供应商 A", null, "GENERAL")),
                        "tnt_demo", "u_tenant", "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isOk());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers")
                                .contentType("application/json")
                                .content(ScmTestSupport.supplierBody("SUP-CROSS-0001",
                                        "跨租户供应商 B", null, "GENERAL")),
                        "tnt_second", "u_tenant", "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isOk());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers")
                                .contentType("application/json")
                                .content(ScmTestSupport.supplierBody("SUP-CROSS-0001",
                                        "同租户重复供应商", null, "GENERAL")),
                        "tnt_demo", "u_tenant", "PROCUREMENT_MANAGER", "scm:supplier:write"))
                .andExpect(status().isConflict());

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/suppliers?keyword=SUP-CROSS-0001"),
                        "tnt_demo", "u_tenant", "PROCUREMENT_MANAGER", "scm:supplier:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("跨租户供应商 A"));
    }
}
