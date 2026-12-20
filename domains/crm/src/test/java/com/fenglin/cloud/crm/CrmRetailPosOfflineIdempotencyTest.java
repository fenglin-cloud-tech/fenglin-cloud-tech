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
import static com.fenglin.cloud.crm.CrmTestSupport.posLine;
import static com.fenglin.cloud.crm.CrmTestSupport.posOrderBody;
import static com.fenglin.cloud.crm.CrmTestSupport.posPayment;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * POS 离线补传幂等：同一 clientOrderNo 重复补传返回原单，
 * 不重复扣库存、不重复写支付、不重复投递 fl.crm.pos.order.paid.v1。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_retail_offline;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmRetailPosOfflineIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_retail_offline";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void offlineReplayReturnsOriginalOrderWithoutDoubleDeduction() throws Exception {
        String clientOrderNo = "OFFLINE-IDEMP-0001";
        String paymentNo = "PAY-OFF-0001";
        String body = posOrderBody(clientOrderNo, "store_demo_001", "pos_demo_002",
                "shift_demo_001", true, posLine("SKU-RETAIL-003", "丰麟保温随行杯 500ml", 2, 100),
                "[" + posPayment(paymentNo, "CASH", 200, null) + "]");

        MvcResult first = mockMvc.perform(as(post("/api/crm/pos/orders")
                                .contentType("application/json").content(body),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.totalAmount").value(200.0))
                .andExpect(jsonPath("$.data.payments.length()").value(1))
                .andExpect(jsonPath("$.data.offline").value(true))
                .andReturn();
        String orderId = CrmTestSupport.readId(first);

        mockMvc.perform(as(post("/api/crm/pos/orders")
                                .contentType("application/json").content(body),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId))
                .andExpect(jsonPath("$.data.paidAmount").value(200.0))
                .andExpect(jsonPath("$.data.payments.length()").value(1));

        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_order WHERE tenant_id = ? AND client_order_no = ?
                """, Integer.class, TENANT, clientOrderNo));
        assertEquals(0, new BigDecimal("58.0000").compareTo(jdbc.queryForObject("""
                SELECT available_quantity FROM crm_retail_inventory
                WHERE tenant_id = ? AND store_id = 'store_demo_001' AND sku_code = 'SKU-RETAIL-003'
                """, BigDecimal.class, TENANT)));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_pos_payment WHERE tenant_id = ? AND payment_no = ?
                """, Integer.class, TENANT, paymentNo));
        assertEquals(1, eventCount("fl.crm.pos.order.paid.v1"));
    }

    @Test
    void offlineOrderWithoutClientOrderNoIsRejected() throws Exception {
        String body = posOrderBody(null, "store_demo_001", "pos_demo_002", "shift_demo_001",
                true, posLine("SKU-RETAIL-003", "丰麟保温随行杯 500ml", 1, 100),
                "[" + posPayment("PAY-OFF-0002", "CASH", 100, null) + "]");

        mockMvc.perform(as(post("/api/crm/pos/orders").contentType("application/json").content(body),
                        TENANT, USER, "CASHIER", PERMS))
                .andExpect(status().isBadRequest());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
