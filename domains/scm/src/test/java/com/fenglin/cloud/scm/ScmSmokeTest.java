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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：供应商准入 → 评分；请购 → 询价 → 订单 → 收货 → 入库；盘点差异调整。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_smoke";
    private static final String[] PERMS = {"scm:supplier:read", "scm:supplier:write",
            "scm:supplier:approve", "scm:purchase:read", "scm:purchase:write",
            "scm:purchase:approve", "scm:inventory:read", "scm:inventory:write",
            "scm:inventory:adjust"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void supplierAdmissionToEvaluation() throws Exception {
        String supplierId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/suppliers").contentType("application/json")
                                        .content(ScmTestSupport.supplierBody("SUP-SMOKE-0001",
                                                "冒烟供应商", "supcat_demo_raw", "KEY")),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/suppliers/" + supplierId + "/evaluations")
                                .contentType("application/json")
                                .content(ScmTestSupport.evaluationBody("2026-Q4", 95, 90, 86, 92)),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalScore").value(91.1))
                .andExpect(jsonPath("$.data.grade").value("A_PLUS"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/suppliers/" + supplierId),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.supplier.latestGradeLabel").value("A+ 优秀"));
    }

    @Test
    void requisitionQuoteOrderReceiptInbound() throws Exception {
        MvcResult requisition = mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions")
                                .contentType("application/json")
                                .content(ScmTestSupport.requisitionBody("冒烟钢板请购",
                                        "mat_demo_001", "SKU-RAW-001", "冷轧钢板", "张", 10, 12)),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String requisitionId = ScmTestSupport.readId(requisition);
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions/" + requisitionId
                                + "/submit").contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/requisitions/" + requisitionId
                                + "/approve").contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());

        String rfqId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(post("/api/scm/rfqs")
                                .contentType("application/json")
                                .content(ScmTestSupport.rfqBody(requisitionId, "冒烟钢板询价")),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String quoteId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/rfqs/" + rfqId + "/quotes")
                                        .contentType("application/json")
                                        .content(ScmTestSupport.quoteBody("sup_demo_001",
                                                "mat_demo_001", "SKU-RAW-001", "冷轧钢板",
                                                10, 11.5, 5)),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        MvcResult order = mockMvc.perform(ScmTestSupport.as(post("/api/scm/rfqs/" + rfqId + "/award")
                                .contentType("application/json")
                                .content("{\"quoteId\":\"" + quoteId + "\"}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amountNet").value(115.0))
                .andReturn();
        String orderId = ScmTestSupport.readId(order);
        String orderLineId = ScmTestSupport.readPath(order, "lines", 0, "id");

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/submit")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId + "/approve")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk());

        String receiptId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/orders/" + orderId + "/receipts")
                                        .contentType("application/json")
                                        .content(ScmTestSupport.receiptBody("RECEIPT",
                                                "wh_demo_001", orderLineId, 10, "SMOKE-BATCH",
                                                "loc_demo_101")),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + receiptId + "/confirm"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/orders/" + orderId),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));

        BigDecimal quantity = jdbc.queryForObject("SELECT SUM(quantity) FROM scm_stock"
                        + " WHERE tenant_id = ? AND material_id = 'mat_demo_001'"
                        + " AND warehouse_id = 'wh_demo_001'", BigDecimal.class, TENANT);
        assertEquals(0, new BigDecimal("508.0000").compareTo(quantity));
    }

    @Test
    void stocktakeDifferenceAdjustment() throws Exception {
        MvcResult stocktake = mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes")
                                .contentType("application/json")
                                .content(ScmTestSupport.stocktakeBody("wh_demo_002", "冒烟盘点")),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String stocktakeId = ScmTestSupport.readId(stocktake);

        String lineId = jdbc.queryForObject("SELECT id FROM scm_stocktake_line"
                + " WHERE stocktake_id = ? AND material_id = 'mat_demo_004'", String.class,
                stocktakeId);
        assertNotNull(lineId);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/start"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/lines/"
                                + lineId + "/count").contentType("application/json")
                                .content(ScmTestSupport.countBody(16)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].differenceQuantity").value(-2.0));
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/complete"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/adjust"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ADJUSTED"));

        BigDecimal quantity = jdbc.queryForObject("SELECT SUM(quantity) FROM scm_stock"
                        + " WHERE tenant_id = ? AND material_id = 'mat_demo_004'"
                        + " AND warehouse_id = 'wh_demo_002'", BigDecimal.class, TENANT);
        assertEquals(0, new BigDecimal("16.0000").compareTo(quantity));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM scm_stock_movement"
                + " WHERE material_id = 'mat_demo_004' AND movement_type = 'STOCKTAKE_LOSS'"
                + " AND source_ref = ?", Integer.class, stocktakeId));
    }
}
