package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 采购状态机：请购 → 询价比价 → 订单 → 审批 → 收货 → 退货；
 * 校验非法状态跳转、收货数量上限、库存联动、价格库与订单/收货事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_purchase;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmPurchaseFlowTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_buyer";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void requisitionToQuoteOrderReceiptAndReturn() throws Exception {
        MvcResult requisition = mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions")
                                .contentType("application/json")
                                .content(ScmTestSupport.requisitionBody("集成测试包装纸箱请购",
                                        "mat_demo_003", "SKU-PKG-001", "瓦楞纸箱", "个", 100, 4.0)),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:read",
                        "scm:purchase:write", "scm:purchase:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalAmount").value(400.0))
                .andReturn();
        String requisitionId = ScmTestSupport.readId(requisition);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/rfqs").contentType("application/json")
                                .content(ScmTestSupport.rfqBody(requisitionId, "草稿请购不可询价")),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:write"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions/" + requisitionId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions/" + requisitionId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions/" + requisitionId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:approve"))
                .andExpect(status().isConflict());

        MvcResult rfq = mockMvc.perform(ScmTestSupport.as(post("/api/scm/rfqs")
                                .contentType("application/json")
                                .content(ScmTestSupport.rfqBody(requisitionId, "集成测试包装纸箱询价")),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String rfqId = ScmTestSupport.readId(rfq);

        MvcResult quote = mockMvc.perform(ScmTestSupport.as(post("/api/scm/rfqs/" + rfqId + "/quotes")
                                .contentType("application/json")
                                .content(ScmTestSupport.quoteBody("sup_demo_001", "mat_demo_003",
                                        "SKU-PKG-001", "瓦楞纸箱", 100, 3.8, 7)),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(380.0))
                .andReturn();
        String quoteId = ScmTestSupport.readId(quote);

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/rfqs/" + rfqId),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rfq.status").value("QUOTING"))
                .andExpect(jsonPath("$.data.quotes.length()").value(1));

        MvcResult order = mockMvc.perform(ScmTestSupport.as(post("/api/scm/rfqs/" + rfqId + "/award")
                                .contentType("application/json")
                                .content("{\"quoteId\":\"" + quoteId + "\",\"remark\":\"价格最优\"}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.amountNet").value(380.0))
                .andExpect(jsonPath("$.data.taxAmount").value(49.4))
                .andExpect(jsonPath("$.data.totalAmount").value(429.4))
                .andReturn();
        String orderId = ScmTestSupport.readId(order);
        String orderLineId = ScmTestSupport.readPath(order, "lines", 0, "id");

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/rfqs/" + rfqId + "/award")
                                .contentType("application/json")
                                .content("{\"quoteId\":\"" + quoteId + "\"}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:approve"))
                .andExpect(status().isConflict());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", "scm:purchase:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = 'fl.scm.purchase.order.approved.v1'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM scm_price_library"
                + " WHERE source = 'ORDER' AND source_ref = ?", Integer.class, orderId));

        MvcResult receipt = mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId
                                        + "/receipts").contentType("application/json")
                                .content(ScmTestSupport.receiptBody("RECEIPT", "wh_demo_001",
                                        orderLineId, 60, "PKG-TEST", "loc_demo_102")),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.totalAmount").value(228.0))
                .andReturn();
        String receiptId = ScmTestSupport.readId(receipt);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/receipts")
                                .contentType("application/json")
                                .content(ScmTestSupport.receiptBody("RECEIPT", "wh_demo_001",
                                        orderLineId, 50, "PKG-TEST", "loc_demo_102")),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:write"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + receiptId + "/confirm"),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = 'fl.scm.goods.receipt.v1'", Integer.class));
        assertEquals(0, new BigDecimal("60.0000").compareTo(jdbc.queryForObject(
                "SELECT received_quantity FROM scm_purchase_order_line WHERE id = ?",
                BigDecimal.class, orderLineId)));
        assertEquals(0, new BigDecimal("1263.0000").compareTo(jdbc.queryForObject(
                "SELECT SUM(quantity) FROM scm_stock WHERE tenant_id = ? AND material_id = ?"
                        + " AND warehouse_id = ?", BigDecimal.class, TENANT, "mat_demo_003",
                "wh_demo_001")));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + receiptId + "/confirm"),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:approve"))
                .andExpect(status().isConflict());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = 'fl.scm.goods.receipt.v1'", Integer.class));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/orders/" + orderId),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_RECEIVED"))
                .andExpect(jsonPath("$.data.lines[0].receivedQuantity").value(60.0));

        MvcResult secondReceipt = mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId
                                        + "/receipts").contentType("application/json")
                                .content(ScmTestSupport.receiptBody("RECEIPT", "wh_demo_001",
                                        orderLineId, 40, "PKG-TEST", "loc_demo_102")),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:write"))
                .andExpect(status().isOk()).andReturn();
        String secondReceiptId = ScmTestSupport.readId(secondReceipt);
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + secondReceiptId + "/confirm"),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:approve"))
                .andExpect(status().isOk());

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/orders/" + orderId),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.lines[0].receivedQuantity").value(100.0));

        MvcResult returnReceipt = mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId
                                        + "/receipts").contentType("application/json")
                                .content(ScmTestSupport.receiptBody("RETURN", "wh_demo_001",
                                        orderLineId, 5, "PKG-TEST", "loc_demo_102")),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("RETURN"))
                .andReturn();
        String returnReceiptId = ScmTestSupport.readId(returnReceipt);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + returnReceiptId + "/confirm"),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:approve"))
                .andExpect(status().isOk());

        assertEquals(0, new BigDecimal("95.0000").compareTo(jdbc.queryForObject(
                "SELECT received_quantity FROM scm_purchase_order_line WHERE id = ?",
                BigDecimal.class, orderLineId)));
        assertEquals(0, new BigDecimal("1298.0000").compareTo(jdbc.queryForObject(
                "SELECT SUM(quantity) FROM scm_stock WHERE tenant_id = ? AND material_id = ?"
                        + " AND warehouse_id = ?", BigDecimal.class, TENANT, "mat_demo_003",
                "wh_demo_001")));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/cancel")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:approve"))
                .andExpect(status().isConflict());

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/prices?materialId=mat_demo_003"),
                        TENANT, USER, "SCM_BUYER", "scm:purchase:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].source").value("ORDER"))
                .andExpect(jsonPath("$.data[0].price").value(3.8));
    }
}
