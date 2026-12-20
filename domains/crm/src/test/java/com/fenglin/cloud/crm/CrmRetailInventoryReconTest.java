package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 渠道库存对账：按渠道上报数量与门店快照生成差异，确认后回写在手数量；
 * 待确认对账单不可重复确认，差异金额按单位成本计算。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_recon;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailInventoryReconTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_recon";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void reconciliationComputesDiffAndAppliesAdjustmentOnConfirm() throws Exception {
        String storeId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores").contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody("ST-RC-001", "对账测试店")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/retail/inventory").contentType("application/json")
                                .content(CrmTestSupport.stockBody(storeId, "SKU-RC-001",
                                        "对账测试商品", 10)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk());

        String reconId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/inventory/reconcile").contentType("application/json")
                                .content(CrmTestSupport.reconBody(storeId, "2026-12-19",
                                        "SKU-RC-001", "对账测试商品", 8)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lineCount").value(1))
                .andExpect(jsonPath("$.data.systemQuantity").value(10.0))
                .andExpect(jsonPath("$.data.channelQuantity").value(8.0))
                .andExpect(jsonPath("$.data.diffQuantity").value(-2.0))
                .andExpect(jsonPath("$.data.diffAmount").value(-20.0))
                .andReturn());

        mockMvc.perform(as(post("/api/crm/retail/inventory/reconciliations/" + reconId + "/confirm"),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.confirmedBy").value(USER));
        assertEquals(0, new BigDecimal("8.0000").compareTo(onHand(storeId, "SKU-RC-001")));

        mockMvc.perform(as(post("/api/crm/retail/inventory/reconciliations/" + reconId + "/confirm"),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_retail_inventory_recon WHERE tenant_id = ?
                    AND status = 'CONFIRMED'
                """, Integer.class, TENANT));
    }

    private BigDecimal onHand(String storeId, String skuCode) {
        return jdbc.queryForObject("""
                SELECT on_hand_quantity FROM crm_retail_inventory
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ?
                """, BigDecimal.class, TENANT, storeId, skuCode);
    }
}
