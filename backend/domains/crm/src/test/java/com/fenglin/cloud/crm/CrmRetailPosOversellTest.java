package com.fenglin.cloud.crm;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static com.fenglin.cloud.crm.CrmTestSupport.checkoutBody;
import static com.fenglin.cloud.crm.CrmTestSupport.posLine;
import static com.fenglin.cloud.crm.CrmTestSupport.posOrderBody;
import static com.fenglin.cloud.crm.CrmTestSupport.posPayment;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 门店库存超卖防护：条件 UPDATE 原子扣减，库存不足整单回滚；
 * 已支付订单不会产生负库存，待支付订单保持待支付且不写入支付。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_oversell;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailPosOversellTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_oversell";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void checkoutBeyondAvailableStockIsRejectedWithoutSideEffects() throws Exception {
        String storeId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores").contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody("ST-OVER-001", "超卖测试店")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String registerId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores/" + storeId + "/registers")
                                .contentType("application/json")
                                .content(CrmTestSupport.registerBody("POS-OVER-01", "超卖测试台")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String shiftId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/shifts").contentType("application/json")
                                .content(CrmTestSupport.shiftBody(storeId, registerId, 0)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/retail/inventory").contentType("application/json")
                                .content(CrmTestSupport.stockBody(storeId, "SKU-OVER-001",
                                        "超卖测试商品", 2)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQuantity").value(2.0));

        String offlineBody = posOrderBody("OVER-OFFLINE-0001", storeId, registerId, shiftId, true,
                posLine("SKU-OVER-001", "超卖测试商品", 3, 100),
                "[" + posPayment("PAY-OVER-OS-0001", "CASH", 300, null) + "]");
        mockMvc.perform(as(post("/api/crm/pos/orders").contentType("application/json")
                                .content(offlineBody), TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_order WHERE tenant_id = ? AND client_order_no = ?
                """, Integer.class, TENANT, "OVER-OFFLINE-0001"));
        assertEquals(0, new BigDecimal("2.0000").compareTo(available(storeId, "SKU-OVER-001")));

        String okBody = posOrderBody("OVER-OFFLINE-0002", storeId, registerId, shiftId, true,
                posLine("SKU-OVER-001", "超卖测试商品", 2, 100),
                "[" + posPayment("PAY-OVER-OS-0002", "CASH", 200, null) + "]");
        mockMvc.perform(as(post("/api/crm/pos/orders").contentType("application/json")
                                .content(okBody), TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));
        assertEquals(0, BigDecimal.ZERO.compareTo(available(storeId, "SKU-OVER-001")));

        String pendingBody = posOrderBody("OVER-ONLINE-0003", storeId, registerId, shiftId, false,
                posLine("SKU-OVER-001", "超卖测试商品", 1, 100), null);
        String pendingOrderId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/pos/orders").contentType("application/json")
                                .content(pendingBody), TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/pos/orders/" + pendingOrderId + "/checkout")
                                .contentType("application/json").content(checkoutBody(
                                        posPayment("PAY-OVER-OS-0003", "CASH", 100, null))),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(0, BigDecimal.ZERO.compareTo(available(storeId, "SKU-OVER-001")));
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_payment WHERE tenant_id = ? AND order_id = ?
                """, Integer.class, TENANT, pendingOrderId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_order WHERE tenant_id = ? AND id = ?
                    AND status = 'PENDING_PAYMENT'
                """, Integer.class, TENANT, pendingOrderId));
    }

    private BigDecimal available(String storeId, String skuCode) {
        return jdbc.queryForObject("""
                SELECT available_quantity FROM crm_retail_inventory
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ?
                """, BigDecimal.class, TENANT, storeId, skuCode);
    }
}
