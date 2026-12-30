package com.fenglin.cloud.crm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C1/C2 集成测试：FIN 发票/收款/作废事件投影到客户 360（幂等），
 * 订单区改由本域销售订单派生；客户主数据变更发布 changed 事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_fin_projection;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmFinanceProjectionTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_projection";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void financeEventsProjectIntoAccount360Idempotently() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/accounts")
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("CUST-PROJ-001", "投影测试客户",
                                        "KA", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String accountId = CrmTestSupport.readId(created);

        String invoiceEvent = envelope("evt_fin_invoice_001", "fl.fin.ar.invoice.issued.v1", """
                {"invoiceId":"fin_inv_001","invoiceNo":"AR-202612-9001",
                 "customerCode":"CUST-PROJ-001","customerName":"投影测试客户",
                 "invoiceDate":"2026-12-20","currency":"CNY","amountNet":1000,
                 "taxAmount":130,"totalAmount":1130,"status":"ISSUED",
                 "externalRef":"{\\"crmAccountId\\":\\"%s\\"}"}
                """.formatted(accountId));
        postEvent("fl.fin.ar.invoice.issued.v1", invoiceEvent).andExpect(status().isOk());
        postEvent("fl.fin.ar.invoice.issued.v1", invoiceEvent).andExpect(status().isOk());

        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_account_invoice_snapshot
                WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = 'fin_inv_001'
                """, Integer.class, TENANT));
        assertEquals("OPEN", jdbc.queryForObject("""
                SELECT status FROM crm_account_invoice_snapshot
                WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = 'fin_inv_001'
                """, String.class, TENANT));

        postEvent("fl.fin.ar.receipt.registered.v1", envelope("evt_fin_receipt_001",
                "fl.fin.ar.receipt.registered.v1", """
                        {"receiptId":"fin_rct_001","receiptNo":"RC-202612-9001",
                         "customerCode":"CUST-PROJ-001","amount":1130,
                         "allocations":[{"invoiceId":"fin_inv_001","amount":1130}]}
                        """)).andExpect(status().isOk());
        postEvent("fl.fin.ar.receipt.registered.v1", envelope("evt_fin_receipt_002",
                "fl.fin.ar.receipt.registered.v1", """
                        {"receiptId":"fin_rct_001","receiptNo":"RC-202612-9001",
                         "customerCode":"CUST-PROJ-001","amount":1130,
                         "allocations":[{"invoiceId":"fin_inv_001","amount":1130}]}
                        """)).andExpect(status().isOk());
        assertEquals(1130.0, jdbc.queryForObject("""
                SELECT paid_amount FROM crm_account_invoice_snapshot
                WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = 'fin_inv_001'
                """, Double.class, TENANT));
        assertEquals("PAID", jdbc.queryForObject("""
                SELECT status FROM crm_account_invoice_snapshot
                WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = 'fin_inv_001'
                """, String.class, TENANT));

        postEvent("fl.fin.ar.invoice.voided.v1", envelope("evt_fin_void_001",
                "fl.fin.ar.invoice.voided.v1", """
                        {"invoiceId":"fin_inv_001","invoiceNo":"AR-202612-9001",
                         "customerCode":"CUST-PROJ-001","reason":"测试作废"}
                        """)).andExpect(status().isOk());
        assertEquals("VOID", jdbc.queryForObject("""
                SELECT status FROM crm_account_invoice_snapshot
                WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = 'fin_inv_001'
                """, String.class, TENANT));
    }

    @Test
    void account360OrdersComeFromCrmSalesOrders() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/accounts")
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("CUST-PROJ-002", "订单派生客户",
                                        "KA", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String accountId = CrmTestSupport.readId(created);

        mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("360 派生订单", accountId, 3, 500)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(get("/api/crm/accounts/" + accountId + "/360"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orders.length()").value(1))
                .andExpect(jsonPath("$.data.orders[0].orderNo").value(
                        Matchers.startsWith("SO-")))
                .andExpect(jsonPath("$.data.orders[0].sourceSystem").value("CRM"))
                .andExpect(jsonPath("$.data.orders[0].amount").value(1500.0));
    }

    @Test
    void accountUpdatePublishesChangedEvent() throws Exception {
        MvcResult created = mockMvc.perform(as(post("/api/crm/accounts")
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("CUST-PROJ-003", "变更测试客户",
                                        "KA", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String accountId = CrmTestSupport.readId(created);
        mockMvc.perform(as(put("/api/crm/accounts/" + accountId)
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("CUST-PROJ-003", "变更后客户",
                                        "A", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        Integer events = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE tenant_id = ?
                  AND topic = 'fl.crm.account.changed.v1'
                """, Integer.class, TENANT);
        assertTrue(events != null && events >= 2, "创建与更新都应发布客户变更事件");
    }

    private ResultActions postEvent(String topic,
                                                                         String body)
            throws Exception {
        return mockMvc.perform(as(post("/internal/events"), TENANT, USER, "SALES_MANAGER", PERMS)
                .header("X-FL-Event-Topic", topic)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String envelope(String eventId, String eventType, String payload) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"source":"integration-test",
                 "tenantId":"tnt_demo","occurredAt":"2026-12-20T10:00:00Z","payload":%s}
                """.formatted(eventId, eventType, payload.trim());
    }
}
