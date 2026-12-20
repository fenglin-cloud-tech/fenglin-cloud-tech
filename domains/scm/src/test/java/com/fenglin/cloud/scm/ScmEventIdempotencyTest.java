package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：重复审批/重复确认不重复投递；安全库存预警同一周期只投递一次。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_event";
    private static final String[] PERMS = {"scm:supplier:read", "scm:supplier:write",
            "scm:supplier:approve", "scm:purchase:read", "scm:purchase:write",
            "scm:purchase:approve", "scm:inventory:read", "scm:inventory:write",
            "scm:inventory:adjust"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedActionsDoNotDuplicateEvents() throws Exception {
        MvcResult supplier = mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers")
                                .contentType("application/json")
                                .content(ScmTestSupport.supplierBody("SUP-EVENT-0001",
                                        "事件幂等供应商", null, "GENERAL")),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String supplierId = ScmTestSupport.readId(supplier);
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.scm.supplier.approved.v1"));

        MvcResult order = mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders")
                                .contentType("application/json")
                                .content(ScmTestSupport.orderBody("sup_demo_001", "ctr_demo_001",
                                        "mat_demo_004", "SKU-IT-001", "工业交换机", 5, 1500)),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderId = ScmTestSupport.readId(order);
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.scm.purchase.order.approved.v1"));

        MvcResult detail = mockMvc.perform(ScmTestSupport.as(get("/api/scm/orders/" + orderId),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderLineId = ScmTestSupport.readPath(detail, "lines", 0, "id");

        MvcResult receipt = mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId
                                        + "/receipts").contentType("application/json")
                                .content(ScmTestSupport.receiptBody("RECEIPT", "wh_demo_002",
                                        orderLineId, 5, "EVENT-BATCH", null)),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String receiptId = ScmTestSupport.readId(receipt);
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + receiptId + "/confirm"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + receiptId + "/confirm"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount("fl.scm.goods.receipt.v1"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/issue")
                                .contentType("application/json")
                                .content(ScmTestSupport.issueBody("mat_demo_004", "wh_demo_002",
                                        null, 14)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk());
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM scm_stock_alert"
                + " WHERE material_id = 'mat_demo_004'", String.class));
        assertEquals(1, eventCount("fl.scm.stock.low.v1"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/issue")
                                .contentType("application/json")
                                .content(ScmTestSupport.issueBody("mat_demo_004", "wh_demo_002",
                                        null, 1)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk());
        assertEquals(1, eventCount("fl.scm.stock.low.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
