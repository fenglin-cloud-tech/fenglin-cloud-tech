package com.fenglin.cloud.scm;

import java.math.BigDecimal;
import java.math.RoundingMode;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 库存与仓储：入库重算移动加权平均成本、出库/调拨、预留与释放、盘点差异调整、
 * 安全库存预警按周期幂等。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_inventory;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmInventoryFlowTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_keeper";
    private static final String[] PERMS = {"scm:inventory:read", "scm:inventory:write",
            "scm:inventory:adjust", "scm:purchase:read", "scm:purchase:write",
            "scm:purchase:approve"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void movingAverageIssueTransferReserveStocktakeAndLowStock() throws Exception {
        String materialId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/materials").contentType("application/json")
                                        .content(ScmTestSupport.materialBody("SKU-TEST-001",
                                                "集成测试物料", "个", 10)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk()).andReturn());

        String warehouseId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/warehouses").contentType("application/json")
                                        .content(ScmTestSupport.warehouseBody("WH-TEST-01",
                                                "集成测试仓")),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String locationId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/warehouses/" + warehouseId + "/locations")
                                        .contentType("application/json")
                                        .content(ScmTestSupport.locationBody("A-01-01", "测试库位")),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk()).andReturn());

        receive(materialId, warehouseId, locationId, 10, 10);
        receive(materialId, warehouseId, locationId, 10, 20);

        assertEquals(0, new BigDecimal("20.0000").compareTo(stockQuantity(materialId, warehouseId)));
        assertEquals(0, new BigDecimal("15.0000").compareTo(stockAvgCost(materialId, warehouseId)));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/issue")
                                .contentType("application/json")
                                .content(ScmTestSupport.issueBody(materialId, warehouseId,
                                        locationId, 4)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(-4.0))
                .andExpect(jsonPath("$.data.unitCost").value(15.0))
                .andExpect(jsonPath("$.data.amount").value(-60.0));

        assertEquals(0, new BigDecimal("16.0000").compareTo(stockQuantity(materialId, warehouseId)));
        assertEquals(0, new BigDecimal("15.0000").compareTo(stockAvgCost(materialId, warehouseId)));

        String secondWarehouseId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/warehouses").contentType("application/json")
                                        .content(ScmTestSupport.warehouseBody("WH-TEST-02",
                                                "集成测试仓二")),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk()).andReturn());
        String secondLocationId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/warehouses/" + secondWarehouseId + "/locations")
                                        .contentType("application/json")
                                        .content(ScmTestSupport.locationBody("B-01-01", "测试库位二")),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/transfer")
                                .contentType("application/json")
                                .content(ScmTestSupport.transferBody(materialId, warehouseId,
                                        secondWarehouseId, secondLocationId, 10)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        assertEquals(0, new BigDecimal("6.0000").compareTo(stockQuantity(materialId, warehouseId)));
        assertEquals(0, new BigDecimal("10.0000").compareTo(
                stockQuantity(materialId, secondWarehouseId)));
        assertEquals(0, new BigDecimal("15.0000").compareTo(
                stockAvgCost(materialId, secondWarehouseId)));

        MvcResult reservation = mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/reserve")
                                .contentType("application/json")
                                .content(ScmTestSupport.reserveBody(materialId, warehouseId, 5)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn();
        String reservationId = ScmTestSupport.readId(reservation);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/issue")
                                .contentType("application/json")
                                .content(ScmTestSupport.issueBody(materialId, warehouseId,
                                        locationId, 2)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/reservations/" + reservationId + "/release")
                                .contentType("application/json").content("{}"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        MvcResult stocktake = mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes")
                                .contentType("application/json")
                                .content(ScmTestSupport.stocktakeBody(warehouseId, "集成测试盘点")),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.lines.length()").value(1))
                .andExpect(jsonPath("$.data.lines[0].bookQuantity").value(6.0))
                .andReturn();
        String stocktakeId = ScmTestSupport.readId(stocktake);
        String lineId = ScmTestSupport.readPath(stocktake, "lines", 0, "id");

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/start"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COUNTING"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/lines/"
                                + lineId + "/count").contentType("application/json")
                                .content(ScmTestSupport.countBody(3)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].differenceQuantity").value(-3.0))
                .andExpect(jsonPath("$.data.lines[0].differenceAmount").value(-45.0));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/complete"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/adjust"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ADJUSTED"))
                .andExpect(jsonPath("$.data.lines[0].adjusted").value(true));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocktakes/" + stocktakeId + "/adjust"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isConflict());

        assertEquals(0, new BigDecimal("3.0000").compareTo(stockQuantity(materialId, warehouseId)));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM scm_stock_movement"
                + " WHERE material_id = ? AND movement_type = 'STOCKTAKE_LOSS'", Integer.class,
                materialId));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/alerts?status=ACTIVE"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM scm_stock_alert"
                + " WHERE material_id = ? AND status = 'ACTIVE'", Integer.class, materialId));
        assertEquals(0, new BigDecimal("3.0000").compareTo(jdbc.queryForObject(
                "SELECT quantity FROM scm_stock_alert WHERE material_id = ?", BigDecimal.class,
                materialId)));

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = 'fl.scm.stock.low.v1'", Integer.class));

        receive(materialId, warehouseId, locationId, 10, 15);
        assertEquals(0, new BigDecimal("13.0000").compareTo(stockQuantity(materialId, warehouseId)));
        assertEquals("RESOLVED", jdbc.queryForObject("SELECT status FROM scm_stock_alert"
                + " WHERE material_id = ?", String.class, materialId));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/stocks/issue")
                                .contentType("application/json")
                                .content(ScmTestSupport.issueBody(materialId, warehouseId,
                                        locationId, 10)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk());

        assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM scm_stock_alert"
                + " WHERE material_id = ?", String.class, materialId));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event"
                + " WHERE topic = 'fl.scm.stock.low.v1'", Integer.class));

        assertEquals(5, jdbc.queryForObject("SELECT COUNT(DISTINCT movement_type)"
                + " FROM scm_stock_movement WHERE material_id = ?", Integer.class, materialId));
    }

    private void receive(String materialId, String warehouseId, String locationId, double quantity,
                         double unitPrice) throws Exception {
        MvcResult order = mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders")
                                .contentType("application/json")
                                .content(ScmTestSupport.orderBody("sup_demo_001", null, materialId,
                                        "SKU-TEST-001", "集成测试物料", quantity, unitPrice)),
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

        MvcResult detail = mockMvc.perform(ScmTestSupport.as(get("/api/scm/orders/" + orderId),
                        TENANT, USER, "PROCUREMENT_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderLineId = ScmTestSupport.readPath(detail, "lines", 0, "id");

        MvcResult receipt = mockMvc.perform(ScmTestSupport.as(post("/api/scm/orders/" + orderId
                                        + "/receipts").contentType("application/json")
                                .content(ScmTestSupport.receiptBody("RECEIPT", warehouseId,
                                        orderLineId, quantity, "BATCH-TEST", locationId)),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String receiptId = ScmTestSupport.readId(receipt);
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/receipts/" + receiptId + "/confirm"),
                        TENANT, USER, "WAREHOUSE_KEEPER", PERMS))
                .andExpect(status().isOk());
    }

    private BigDecimal stockQuantity(String materialId, String warehouseId) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM scm_stock"
                        + " WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?",
                BigDecimal.class, TENANT, materialId, warehouseId);
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal stockAvgCost(String materialId, String warehouseId) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(quantity * avg_cost)"
                        + " / NULLIF(SUM(quantity), 0), 0) FROM scm_stock"
                        + " WHERE tenant_id = ? AND material_id = ? AND warehouse_id = ?",
                BigDecimal.class, TENANT, materialId, warehouseId);
        return value == null ? BigDecimal.ZERO : value.setScale(4, RoundingMode.HALF_UP);
    }
}
