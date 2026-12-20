package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static com.fenglin.cloud.crm.CrmTestSupport.fullRefundBody;
import static com.fenglin.cloud.crm.CrmTestSupport.posLine;
import static com.fenglin.cloud.crm.CrmTestSupport.posOrderBody;
import static com.fenglin.cloud.crm.CrmTestSupport.posPayment;
import static com.fenglin.cloud.crm.CrmTestSupport.promotionBody;
import static com.fenglin.cloud.crm.CrmTestSupport.refundBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 退货冲正：按行净额（含促销分摊）计算退款，累计不超过已支付金额与可退数量；
 * 退款原子恢复库存并冲减销量；重复退款单号幂等且不重复投递事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_refund;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailPosRefundTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_refund";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void refundReversesPromotionAllocationAndInventory() throws Exception {
        String storeId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores").contentType("application/json")
                                .content(CrmTestSupport.retailStoreBody("ST-RF-001", "退款测试店")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String registerId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/stores/" + storeId + "/registers")
                                .contentType("application/json")
                                .content(CrmTestSupport.registerBody("POS-RF-01", "退款测试台")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String shiftId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/retail/shifts").contentType("application/json")
                                .content(CrmTestSupport.shiftBody(storeId, registerId, 500)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/retail/inventory").contentType("application/json")
                                .content(CrmTestSupport.stockBody(storeId, "SKU-RF-001",
                                        "退款测试商品", 10)),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk());

        String promotionId = CrmTestSupport.readId(mockMvc.perform(as(
                        post("/api/crm/promotions").contentType("application/json")
                                .content(promotionBody("PR-RF-0001", "退款测试九折",
                                        "PERCENT_DISCOUNT", storeId, 0, "0.1000", null,
                                        "2026-12-19T00:00:00Z", "2026-12-21T23:59:59Z")),
                        TENANT, USER, "STORE_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/crm/promotions/" + promotionId + "/publish"), TENANT, USER,
                        "STORE_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        MvcResult sold = mockMvc.perform(as(post("/api/crm/pos/orders")
                                .contentType("application/json")
                                .content(posOrderBody("RF-ORDER-0001", storeId, registerId, shiftId,
                                        false, posLine("SKU-RF-001", "退款测试商品", 2, 100),
                                        "[" + posPayment("PAY-RF-0001", "CASH", 180, null) + "]")),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.subtotalAmount").value(200.0))
                .andExpect(jsonPath("$.data.promotionDiscountAmount").value(20.0))
                .andExpect(jsonPath("$.data.totalAmount").value(180.0))
                .andExpect(jsonPath("$.data.lines[0].promotionDiscountAmount").value(20.0))
                .andReturn();
        String orderId = CrmTestSupport.readId(sold);
        String lineId = CrmTestSupport.readPath(sold, "lines", 0, "id");
        assertEquals(0, new BigDecimal("8.0000").compareTo(available(storeId, "SKU-RF-001")));

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/refunds")
                                .contentType("application/json")
                                .content(refundBody("RF-REFUND-0001", "部分退货", lineId, 1)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_REFUNDED"))
                .andExpect(jsonPath("$.data.refundedAmount").value(90.0))
                .andExpect(jsonPath("$.data.refunds.length()").value(1))
                .andExpect(jsonPath("$.data.lines[0].refundedQuantity").value(1.0))
                .andExpect(jsonPath("$.data.lines[0].refundedAmount").value(90.0));
        assertEquals(0, new BigDecimal("9.0000").compareTo(available(storeId, "SKU-RF-001")));

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/refunds")
                                .contentType("application/json")
                                .content(refundBody("RF-REFUND-0001", "部分退货", lineId, 1)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refundedAmount").value(90.0))
                .andExpect(jsonPath("$.data.refunds.length()").value(1));
        assertEquals(0, new BigDecimal("9.0000").compareTo(available(storeId, "SKU-RF-001")));

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/refunds")
                                .contentType("application/json")
                                .content(fullRefundBody("RF-REFUND-0002", "整单退货")),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"))
                .andExpect(jsonPath("$.data.refundedAmount").value(180.0))
                .andExpect(jsonPath("$.data.refunds.length()").value(2))
                .andExpect(jsonPath("$.data.payments[0].status").value("REFUNDED"));
        assertEquals(0, new BigDecimal("10.0000").compareTo(available(storeId, "SKU-RF-001")));
        assertEquals(0, BigDecimal.ZERO.compareTo(jdbc.queryForObject("""
                SELECT sold_quantity FROM crm_retail_inventory
                WHERE tenant_id = ? AND store_id = ? AND sku_code = 'SKU-RF-001'
                """, BigDecimal.class, TENANT, storeId)));

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/refunds")
                                .contentType("application/json")
                                .content(fullRefundBody("RF-REFUND-0003", "重复退货")),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.crm.pos.order.paid.v1"));
        assertEquals(2, eventCount("fl.crm.pos.refunded.v1"));
        assertEquals(1, eventCount("fl.crm.promotion.published.v1"));
    }

    private BigDecimal available(String storeId, String skuCode) {
        return jdbc.queryForObject("""
                SELECT available_quantity FROM crm_retail_inventory
                WHERE tenant_id = ? AND store_id = ? AND sku_code = ?
                """, BigDecimal.class, TENANT, storeId, skuCode);
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
