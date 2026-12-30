package com.fenglin.cloud.crm;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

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
 * POS 支付幂等与重复支付：同一支付单号重放不重复入账；
 * 订单已支付后再次支付返回 409；渠道流水号跨单重复返回 409；超额支付拒绝且不扣库存。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_payment;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailPosPaymentTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_payment";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void duplicatePaymentReplayIsIdempotentAndNewPaymentRejected() throws Exception {
        BigDecimal before = available("SKU-RETAIL-002");
        String orderId = createPendingOrder("PAY-DUP-ORDER-1", 3, 100);
        String payment = posPayment("PAY-DUP-0001", "CASH", 300, "TX-DUP-0001");

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/checkout")
                                .contentType("application/json").content(checkoutBody(payment)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(300.0))
                .andExpect(jsonPath("$.data.payments.length()").value(1));

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/checkout")
                                .contentType("application/json").content(checkoutBody(payment)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paidAmount").value(300.0))
                .andExpect(jsonPath("$.data.payments.length()").value(1));

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/checkout")
                                .contentType("application/json")
                                .content(checkoutBody(posPayment("PAY-DUP-0002", "CASH", 1, null))),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isConflict());

        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_payment WHERE tenant_id = ? AND order_id = ?
                """, Integer.class, TENANT, orderId));
        assertEquals(1, eventCount("fl.crm.pos.order.paid.v1", orderId));
        assertEquals(0, before.subtract(new BigDecimal("3.0000")).compareTo(
                available("SKU-RETAIL-002")));
    }

    @Test
    void mixedPaymentWithoutPaymentNoGetsDistinctNumbers() throws Exception {
        String orderId = createPendingOrder("PAY-MIX-ORDER-1", 2, 50);
        String payments = """
                {"method":"CASH","amount":60,"transactionNo":"TX-MIX-CASH"},
                {"method":"WECHAT","amount":40,"transactionNo":"TX-MIX-WECHAT"}
                """;
        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/checkout")
                                .contentType("application/json").content(checkoutBody(payments)),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.payments.length()").value(2));
        assertEquals(2, jdbc.queryForObject("""
                SELECT COUNT(DISTINCT payment_no) FROM crm_pos_payment
                WHERE tenant_id = ? AND order_id = ?
                """, Integer.class, TENANT, orderId));
    }

    @Test
    void duplicateChannelTransactionIsRejected() throws Exception {
        String firstOrder = createPendingOrder("PAY-TXN-ORDER-1", 1, 100);
        mockMvc.perform(as(post("/api/crm/pos/orders/" + firstOrder + "/checkout")
                                .contentType("application/json").content(checkoutBody(
                                        posPayment("PAY-TXN-0001", "WECHAT", 100, "TX-SAME-0001"))),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk());

        String secondOrder = createPendingOrder("PAY-TXN-ORDER-2", 1, 100);
        mockMvc.perform(as(post("/api/crm/pos/orders/" + secondOrder + "/checkout")
                                .contentType("application/json").content(checkoutBody(
                                        posPayment("PAY-TXN-0002", "WECHAT", 100, "TX-SAME-0001"))),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(MockMvcRequestBuilders
                                .get("/api/crm/pos/orders/" + secondOrder), TENANT, USER, "CASHIER",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.payments.length()").value(0));
    }

    @Test
    void overpaymentIsRejectedWithoutStockDeduction() throws Exception {
        BigDecimal before = available("SKU-RETAIL-003");
        String orderId = createPendingOrder("PAY-OVER-ORDER-1", 1, 100);

        mockMvc.perform(as(post("/api/crm/pos/orders/" + orderId + "/checkout")
                                .contentType("application/json").content(checkoutBody(
                                        posPayment("PAY-OVER-0001", "CASH", 150, null))),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isBadRequest());

        assertEquals(0, before.compareTo(available("SKU-RETAIL-003")));
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_payment WHERE tenant_id = ? AND order_id = ?
                """, Integer.class, TENANT, orderId));
    }

    private String createPendingOrder(String tag, double quantity, double unitPrice)
            throws Exception {
        String body = posOrderBody(tag, "store_demo_001", "pos_demo_002", "shift_demo_001", false,
                posLine("SKU-RETAIL-002", "丰麟胶囊咖啡 60 粒装", quantity, unitPrice), null);
        return CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/pos/orders")
                                .contentType("application/json").content(body),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andReturn());
    }

    private BigDecimal available(String skuCode) {
        return jdbc.queryForObject("""
                SELECT available_quantity FROM crm_retail_inventory
                WHERE tenant_id = ? AND store_id = 'store_demo_001' AND sku_code = ?
                """, BigDecimal.class, TENANT, skuCode);
    }

    private int eventCount(String topic, String marker) {
        Integer value = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + marker + "%");
        return value == null ? 0 : value;
    }
}
