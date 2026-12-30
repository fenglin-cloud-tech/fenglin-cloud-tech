package com.fenglin.cloud.scm;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 种子数据覆盖：两个演示租户的运单与轨迹、运费结算与对账明细、运输异常与赔付、
 * 需求历史与预测（含准确率）、安全库存、补货策略、补货/调拨建议、缺料与齐套预警。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_lr_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class ScmLogisticsReplenishmentSeedTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void logisticsSeedCoversShipmentTrackSettlementAndClaim() {
        assertEquals(4, count("scm_carrier"));
        assertEquals(4, count("scm_carrier_lane"));
        assertEquals(3, count("scm_transport_plan"));
        assertEquals(4, count("scm_transport_plan_line"));
        assertEquals(3, count("scm_shipment"));
        assertEquals(4, count("scm_shipment_line"));
        assertEquals(8, count("scm_shipment_track"));
        assertEquals(2, count("scm_freight_settlement"));
        assertEquals(2, count("scm_freight_settlement_line"));
        assertEquals(1, count("scm_transport_exception"));

        Map<String, Object> shipment = jdbc.queryForMap("SELECT id, tenant_id, shipment_no, plan_id, plan_no, "
                + "carrier_id, carrier_name, lane_id, lane_code, origin_name, destination_name, transport_mode, "
                + "status, ship_date, expected_arrival, departed_at, delivered_at, receiver, driver, vehicle_no, "
                + "total_quantity, total_weight, total_volume, freight_amount, deduction_amount, payable_amount, "
                + "settlement_id, settled, remark, created_at, updated_at FROM scm_shipment"
                + " WHERE tenant_id = 'tnt_demo' AND id = 'shp_demo_002'");
        assertEquals("DELIVERED", shipment.get("status"));
        assertEquals(0, new BigDecimal("3100.00").compareTo((BigDecimal) shipment.get("freight_amount")));
        assertEquals(0, new BigDecimal("300.00").compareTo((BigDecimal) shipment.get("deduction_amount")));
        assertEquals(0, new BigDecimal("2800.00").compareTo((BigDecimal) shipment.get("payable_amount")));
        assertEquals("fs_demo_001", shipment.get("settlement_id"));

        assertEquals(4, countWhere("scm_shipment_track", "shipment_id = 'shp_demo_002'"));
        assertEquals(1, countWhere("scm_freight_settlement",
                "status = 'DRAFT' AND tenant_id = 'tnt_demo'"));
        assertEquals(1, countWhere("scm_freight_settlement",
                "status = 'CONFIRMED' AND tenant_id = 'tnt_second'"));
        assertEquals("APPROVED", jdbc.queryForObject("SELECT claim_status FROM"
                + " scm_transport_exception WHERE id = 'tex_demo_001'", String.class));

        // 租户隔离：第二租户看不到第一租户的运单与结算单
        assertEquals(1, countWhere("scm_shipment", "tenant_id = 'tnt_second'"));
        assertEquals(1, countWhere("scm_freight_settlement", "tenant_id = 'tnt_second'"));
    }

    @Test
    void replenishmentSeedCoversForecastSafetyStockAndSuggestions() {
        assertEquals(35, count("scm_demand_history"));
        assertEquals(3, count("scm_demand_forecast"));
        assertEquals(5, count("scm_demand_forecast_line"));
        assertEquals(4, count("scm_safety_stock_policy"));
        assertEquals(5, count("scm_replenishment_policy"));
        assertEquals(4, count("scm_replenishment_suggestion"));
        assertEquals(2, count("scm_shortage_alert"));

        Map<String, Object> forecast = jdbc.queryForMap("SELECT id, tenant_id, forecast_no, period_no, warehouse_id, "
                + "warehouse_name, scope, method, window_periods, smoothing_alpha, status, item_count, "
                + "total_forecast_qty, avg_accuracy, run_by, run_at, confirmed_by, confirmed_at, remark, created_at, "
                + "updated_at FROM scm_demand_forecast"
                + " WHERE id = 'fc_demo_001'");
        assertEquals("CONFIRMED", forecast.get("status"));
        assertEquals("MOVING_AVERAGE", forecast.get("method"));
        assertEquals(2, ((Number) forecast.get("item_count")).intValue());
        assertEquals(0, new BigDecimal("1583.3333")
                .compareTo((BigDecimal) forecast.get("total_forecast_qty")));
        assertEquals(0, new BigDecimal("98.55").compareTo((BigDecimal) forecast.get("avg_accuracy")));

        assertEquals(1, countWhere("scm_replenishment_suggestion", "suggestion_type = 'TRANSFER'"));
        assertEquals(4, countWhere("scm_replenishment_suggestion", "status = 'OPEN'"));
        assertEquals(1, countWhere("scm_replenishment_suggestion",
                "material_id = 'mat_demo_001' AND suggested_qty = 322.0000"));
        assertEquals(2, countWhere("scm_replenishment_policy", "policy_type = 'REORDER_POINT'"));
        assertEquals(1, countWhere("scm_shortage_alert", "alert_type = 'KITTING'"));
        assertEquals(1, countWhere("scm_shortage_alert", "alert_type = 'MATERIAL_SHORTAGE'"));

        BigDecimal kittingRate = jdbc.queryForObject("SELECT kitting_rate FROM scm_shortage_alert"
                + " WHERE id = 'sha_demo_001'", BigDecimal.class);
        assertEquals(0, new BigDecimal("49.03").compareTo(kittingRate));

        BigDecimal safetyStock = jdbc.queryForObject("SELECT safety_stock FROM"
                + " scm_safety_stock_policy WHERE id = 'ssp_demo_001'", BigDecimal.class);
        assertTrue(safetyStock.signum() > 0);
    }

    private int count(String table) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return value == null ? 0 : value;
    }

    private int countWhere(String table, String where) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where,
                Integer.class);
        return value == null ? 0 : value;
    }
}
