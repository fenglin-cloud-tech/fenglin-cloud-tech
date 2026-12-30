package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 零售权限点：读写、收银、退款、交班、日结、促销、全渠道与库存对账逐项校验；
 * 缺身份/租户 401，跨租户读取 404（防止越权读取他租户单据）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailPermissionTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_perm";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void storeAndShiftPermissionsAreEnforced() throws Exception {
        mockMvc.perform(as(get("/api/crm/retail/stores"), TENANT, USER, "VIEWER",
                        "crm:retail:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/retail/stores"), TENANT, USER, "VIEWER",
                        "crm:retail:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/retail/stores").contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody("ST-PERM-0001", "越权门店")),
                        TENANT, USER, "VIEWER", "crm:retail:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/retail/shifts").contentType("application/json")
                                .content(CrmTestSupport.shiftBody("store_demo_001", "pos_demo_001", 0)),
                        TENANT, USER, "VIEWER", "crm:retail:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/pos/shifts/close").contentType("application/json")
                                .content(CrmTestSupport.shiftCloseBody("shift_demo_001", 0)),
                        TENANT, USER, "VIEWER", "crm:retail:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/pos/dayclose").contentType("application/json")
                                .content(CrmTestSupport.daycloseBody("store_demo_001", "2026-12-20", 0)),
                        TENANT, USER, "VIEWER", "crm:pos:shift"))
                .andExpect(status().isForbidden());
    }

    @Test
    void posPermissionsAreSeparatedByAction() throws Exception {
        mockMvc.perform(as(get("/api/crm/pos/orders"), TENANT, USER, "VIEWER", "crm:pos:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/pos/orders"), TENANT, USER, "VIEWER", "crm:pos:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/pos/orders").contentType("application/json")
                                .content("{}"), TENANT, USER, "VIEWER", "crm:pos:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/pos/orders/pos_order_demo_001/checkout")
                                .contentType("application/json").content("[]"),
                        TENANT, USER, "VIEWER", "crm:pos:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/pos/orders/pos_order_demo_001/refunds")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "VIEWER", "crm:pos:write"))
                .andExpect(status().isForbidden());
    }

    @Test
    void promotionAndOmniPermissionsAreEnforced() throws Exception {
        mockMvc.perform(as(get("/api/crm/promotions"), TENANT, USER, "VIEWER", "crm:promo:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/promotions"), TENANT, USER, "VIEWER", "crm:promo:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/promotions").contentType("application/json")
                                .content("{}"), TENANT, USER, "VIEWER", "crm:promo:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/pricing/calculate").contentType("application/json")
                                .content("{}"), TENANT, USER, "VIEWER", "crm:promo:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/crm/omni/orders"), TENANT, USER, "VIEWER", "crm:omni:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/omni/orders"), TENANT, USER, "VIEWER", "crm:omni:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/omni/orders").contentType("application/json")
                                .content("{}"), TENANT, USER, "VIEWER", "crm:omni:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/omni/orders/omni_demo_001/split")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "VIEWER", "crm:omni:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/omni/fulfillments/ff_demo/ship")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "VIEWER", "crm:omni:split"))
                .andExpect(status().isForbidden());
    }

    @Test
    void inventoryPermissionsAreEnforced() throws Exception {
        mockMvc.perform(as(get("/api/crm/retail/inventory"), TENANT, USER, "VIEWER",
                        "crm:inventory:write"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/crm/retail/inventory"), TENANT, USER, "VIEWER",
                        "crm:inventory:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/retail/inventory").contentType("application/json")
                                .content("{}"), TENANT, USER, "VIEWER", "crm:inventory:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/crm/retail/inventory/reconcile")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "VIEWER", "crm:inventory:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingIdentityTenantAndCrossTenantReadsAreRejected() throws Exception {
        mockMvc.perform(get("/api/crm/retail/stores"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/crm/pos/orders")
                        .header("X-FL-User", "u_no_tenant")
                        .header("X-FL-Perms", "crm:pos:read"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(as(get("/api/crm/pos/orders/pos_order_demo_001"), "tnt_second", USER,
                        "VIEWER", "crm:pos:read"))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/crm/omni/orders/omni_demo_001"), "tnt_second", USER,
                        "VIEWER", "crm:omni:read"))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/crm/retail/inventory?storeId=store_demo_001"), "tnt_second",
                        USER, "VIEWER", "crm:inventory:read"))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers
                        .jsonPath("$.data.length()").value(0));
    }
}
