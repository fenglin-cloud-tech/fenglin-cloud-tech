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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 冒烟：SCM-04「运输计划 → 运单 → 签收 → 运费结算」与
 * SCM-05「需求预测 → 安全库存 → 补货建议 → 调拨建议」两条主链路，
 * 含运输异常赔付对运费的影响与缺料齐套扫描。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_lr_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmLogisticsReplenishmentSmokeTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_lr_smoke";
    private static final String[] LOGISTICS = {"scm:logistics:read", "scm:logistics:write",
            "scm:logistics:settle"};
    private static final String[] REPLENISH = {"scm:replenish:read", "scm:replenish:write",
            "scm:replenish:run"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void transportPlanToShipmentDeliveryAndFreightSettlement() throws Exception {
        String carrierId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/carriers").contentType("application/json")
                                        .content(ScmTestSupport.carrierBody("CAR-SMOKE-0001",
                                                "冒烟承运商")),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.carrierTypeLabel").value("公路运输"))
                .andReturn());

        String laneId = ScmTestSupport.readId(mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/carriers/" + carrierId + "/lanes")
                                        .contentType("application/json")
                                        .content(ScmTestSupport.laneBody("SMOKE-SH-SZ", "上海", "苏州",
                                                110, 200, 0.8, 1.2, 260)),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.laneCode").value("SMOKE-SH-SZ"))
                .andReturn());

        MvcResult plan = mockMvc.perform(ScmTestSupport.as(post("/api/scm/transport-plans")
                                .contentType("application/json")
                                .content(ScmTestSupport.planBody(carrierId, laneId, "wh_demo_001",
                                        "wh_demo_002", "2026-12-19", "2026-12-21",
                                        100, 2000, 6)),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plan.status").value("PLANNED"))
                .andExpect(jsonPath("$.data.plan.totalWeight").value(2000.0))
                .andExpect(jsonPath("$.data.plan.estimatedFreight").value(1932.0))
                .andExpect(jsonPath("$.data.plan.loadRate").value(100.0))
                .andExpect(jsonPath("$.data.lines.length()").value(1))
                .andReturn();
        String planId = ScmTestSupport.readPath(plan, "plan", "id");

        MvcResult dispatch = mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/transport-plans/" + planId + "/dispatch"),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CREATED"))
                .andExpect(jsonPath("$.data.freightAmount").value(1932.0))
                .andExpect(jsonPath("$.data.payableAmount").value(1932.0))
                .andExpect(jsonPath("$.data.shipmentNo").isNotEmpty())
                .andReturn();
        String shipmentId = ScmTestSupport.readId(dispatch);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shipments/" + shipmentId + "/tracks")
                                .contentType("application/json")
                                .content(ScmTestSupport.trackBody("TRANSIT", "沪宁高速无锡段",
                                        "正常在途")),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nodeType").value("TRANSIT"))
                .andExpect(jsonPath("$.data.nodeTypeLabel").value("在途中转"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shipments/" + shipmentId + "/depart")
                                .contentType("application/json")
                                .content("{\"driver\":\"冒烟司机\",\"vehicleNo\":\"沪A·T0001\"}"),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_TRANSIT"))
                .andExpect(jsonPath("$.data.driver").value("冒烟司机"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shipments/" + shipmentId + "/deliver")
                                .contentType("application/json")
                                .content(ScmTestSupport.deliverBody("冒烟签收人",
                                        "2026-12-20T10:00:00Z")),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"))
                .andExpect(jsonPath("$.data.statusLabel").value("已签收"))
                .andExpect(jsonPath("$.data.onTime").value(true));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/shipments/" + shipmentId),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tracks.length()").value(4))
                .andExpect(jsonPath("$.data.lines.length()").value(1));

        assertEquals(1, eventCount("fl.scm.shipment.delivered.v1"));

        MvcResult settlement = mockMvc.perform(ScmTestSupport.as(post("/api/scm/freight-settlements")
                                .contentType("application/json")
                                .content(ScmTestSupport.settlementBody(carrierId, "2026-12")),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.settlement.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.settlement.shipmentCount").value(1))
                .andExpect(jsonPath("$.data.settlement.totalFreight").value(1932.0))
                .andExpect(jsonPath("$.data.settlement.payableAmount").value(1932.0))
                .andExpect(jsonPath("$.data.lines.length()").value(1))
                .andReturn();
        String settlementId = ScmTestSupport.readPath(settlement, "settlement", "id");

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/freight-settlements/" + settlementId
                                + "/reconcile").contentType("application/json")
                                .content(ScmTestSupport.reconcileBody(shipmentId, 1900.00)),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.settlement.status").value("DISPUTED"))
                .andExpect(jsonPath("$.data.settlement.mismatchCount").value(1))
                .andExpect(jsonPath("$.data.lines[0].varianceAmount").value(-32.0));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/freight-settlements/" + settlementId
                                + "/reconcile").contentType("application/json")
                                .content(ScmTestSupport.reconcileBody(shipmentId, 1932.00)),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.settlement.status").value("RECONCILED"))
                .andExpect(jsonPath("$.data.settlement.matchedCount").value(1));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/freight-settlements/" + settlementId
                                + "/confirm"), TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.settlement.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.settlement.payableAmount").value(1932.0));

        assertEquals(Boolean.TRUE, jdbc.queryForObject("SELECT settled FROM scm_shipment"
                + " WHERE tenant_id = ? AND id = ?", Boolean.class, TENANT, shipmentId));
    }

    @Test
    void transportExceptionClaimReducesShipmentPayable() throws Exception {
        MvcResult exception = mockMvc.perform(ScmTestSupport.as(post("/api/scm/transport-exceptions")
                                .contentType("application/json")
                                .content(ScmTestSupport.exceptionBody("shp_demo_001", "DELAY", 500)),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.exceptionTypeLabel").value("运输延误"))
                .andExpect(jsonPath("$.data.claimStatus").value("NONE"))
                .andReturn();
        String exceptionId = ScmTestSupport.readId(exception);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/transport-exceptions/" + exceptionId
                                + "/claim").contentType("application/json")
                                .content(ScmTestSupport.claimBody(200.00)),
                        TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLAIMED"))
                .andExpect(jsonPath("$.data.claimStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.compensationAmount").value(200.0));

        BigDecimal payable = jdbc.queryForObject("SELECT payable_amount FROM scm_shipment"
                + " WHERE tenant_id = ? AND id = 'shp_demo_001'", BigDecimal.class, TENANT);
        assertEquals(0, new BigDecimal("1732.00").compareTo(payable));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/transport-exceptions/" + exceptionId
                                + "/close"), TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/transport-exceptions/" + exceptionId
                                + "/close"), TENANT, USER, "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isConflict());
    }

    @Test
    void forecastSafetyStockReplenishmentAndTransferSuggestions() throws Exception {
        MvcResult accuracyForecast = mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/demand-forecasts/run").contentType("application/json")
                                        .content(ScmTestSupport.forecastRunBody("2026-11",
                                                "wh_demo_001", "MOVING_AVERAGE", 3, 0.3)),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.forecast.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.forecast.methodLabel").value("移动平均"))
                .andExpect(jsonPath("$.data.lines.length()").value(3))
                .andExpect(jsonPath("$.data.lines[0].forecastQty").value(446.6667))
                .andReturn();
        String accuracyForecastId = ScmTestSupport.readPath(accuracyForecast, "forecast", "id");

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/demand-forecasts/" + accuracyForecastId
                                + "/accuracy"), TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].actualQty").value(440.0))
                .andExpect(jsonPath("$.data.lines[0].accuracyRate").value(98.48))
                .andExpect(jsonPath("$.data.forecast.avgAccuracy").value(97.63));

        MvcResult forecast = mockMvc.perform(ScmTestSupport.as(
                                post("/api/scm/demand-forecasts/run").contentType("application/json")
                                        .content(ScmTestSupport.forecastRunBody("2026-12",
                                                "wh_demo_001", "MOVING_AVERAGE", 3, 0.3)),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].forecastQty").value(440.0))
                .andReturn();
        String forecastId = ScmTestSupport.readPath(forecast, "forecast", "id");
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/demand-forecasts/" + forecastId
                                + "/confirm").contentType("application/json").content("{}"),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/safety-stock-policies")
                                .contentType("application/json")
                                .content(ScmTestSupport.safetyStockBody("mat_demo_002",
                                        "wh_demo_001", 0.95, 7)),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.zScore").value(1.65))
                .andExpect(jsonPath("$.data.serviceLevelPercent").value(95.0))
                .andExpect(jsonPath("$.data.calcBasis").value("SERVICE_LEVEL"));

        BigDecimal safetyStock = jdbc.queryForObject("SELECT safety_stock FROM scm_safety_stock_policy"
                + " WHERE tenant_id = ? AND material_id = 'mat_demo_002'", BigDecimal.class, TENANT);
        assertNotNull(safetyStock);
        assertTrue(safetyStock.compareTo(new BigDecimal("11.00")) > 0
                && safetyStock.compareTo(new BigDecimal("13.00")) < 0, safetyStock.toString());
        BigDecimal reorderPoint = jdbc.queryForObject("SELECT reorder_point FROM scm_safety_stock_policy"
                + " WHERE tenant_id = ? AND material_id = 'mat_demo_002'", BigDecimal.class, TENANT);
        assertTrue(reorderPoint.compareTo(new BigDecimal("150.00")) > 0
                && reorderPoint.compareTo(new BigDecimal("155.00")) < 0, reorderPoint.toString());

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/replenishment-policies")
                                .contentType("application/json")
                                .content(ScmTestSupport.policyBody("mat_demo_002", "wh_demo_001",
                                        "MIN_MAX", 900, 2000, 0, 500, 7)),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyTypeLabel").value("最小最大"));

        MvcResult run = mockMvc.perform(ScmTestSupport.as(post("/api/scm/replenishment/run")
                                .contentType("application/json")
                                .content(ScmTestSupport.replenishRunBody("2027-01")),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodNo").value("2027-01"))
                .andReturn();
        int created = Integer.parseInt(ScmTestSupport.readField(run, "createdCount"));
        assertTrue(created >= 4, "至少生成 4 条建议（含调拨建议），实际 " + created);
        assertEquals(created, eventCountByPeriod("2027-01"));

        BigDecimal replenishQty = jdbc.queryForObject("SELECT suggested_qty"
                + " FROM scm_replenishment_suggestion WHERE tenant_id = ? AND period_no = '2027-01'"
                + " AND suggestion_type = 'REPLENISH' AND material_id = 'mat_demo_002'",
                BigDecimal.class, TENANT);
        assertEquals(0, new BigDecimal("1200.0000").compareTo(replenishQty));

        BigDecimal transferQty = jdbc.queryForObject("SELECT suggested_qty"
                + " FROM scm_replenishment_suggestion WHERE tenant_id = ? AND period_no = '2027-01'"
                + " AND suggestion_type = 'TRANSFER' AND material_id = 'mat_demo_001'",
                BigDecimal.class, TENANT);
        assertEquals(0, new BigDecimal("100.0000").compareTo(transferQty));
        assertEquals("wh_demo_002", jdbc.queryForObject("SELECT source_warehouse_id"
                + " FROM scm_replenishment_suggestion WHERE tenant_id = ? AND period_no = '2027-01'"
                + " AND suggestion_type = 'TRANSFER' AND material_id = 'mat_demo_001'",
                String.class, TENANT));

        int eventsAfterFirstRun = eventCount("fl.scm.replenishment.suggested.v1");
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/replenishment/run")
                                .contentType("application/json")
                                .content(ScmTestSupport.replenishRunBody("2027-01")),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(0))
                .andExpect(jsonPath("$.data.eventCount").value(0));
        assertEquals(eventsAfterFirstRun, eventCount("fl.scm.replenishment.suggested.v1"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shortage-alerts/scan")
                                .contentType("application/json")
                                .content(ScmTestSupport.shortageScanBody("2027-06")),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(4));

        BigDecimal kittingRate = jdbc.queryForObject("SELECT kitting_rate FROM scm_shortage_alert"
                + " WHERE tenant_id = ? AND material_id = 'mat_demo_002' AND alert_type ="
                + " 'MATERIAL_SHORTAGE' AND status = 'OPEN'", BigDecimal.class, TENANT);
        assertEquals(0, new BigDecimal("88.89").compareTo(kittingRate));
        assertEquals(0, new BigDecimal("100.0000").compareTo(jdbc.queryForObject(
                "SELECT shortage_qty FROM scm_shortage_alert WHERE tenant_id = ?"
                        + " AND material_id = 'mat_demo_002' AND status = 'OPEN'",
                BigDecimal.class, TENANT)));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shortage-alerts/scan")
                                .contentType("application/json")
                                .content(ScmTestSupport.shortageScanBody("2027-06")),
                        TENANT, USER, "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(0))
                .andExpect(jsonPath("$.data.updatedCount").value(4));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private int eventCountByPeriod(String periodNo) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?"
                        + " AND payload LIKE ?", Integer.class, "fl.scm.replenishment.suggested.v1",
                "%\"periodNo\":\"" + periodNo + "\"%");
        return value == null ? 0 : value;
    }
}
