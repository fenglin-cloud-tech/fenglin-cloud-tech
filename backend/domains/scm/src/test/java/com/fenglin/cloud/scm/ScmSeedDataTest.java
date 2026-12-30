package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 种子数据：覆盖请购 → 询价 → 订单 → 收货、库存出入与盘点、供应商评分，两个演示租户各一套。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class ScmSeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedCoversSupplierPurchaseAndInventoryFlows() {
        assertEquals(8, count("SELECT COUNT(*) FROM scm_supplier"));
        assertEquals(6, count("SELECT COUNT(*) FROM scm_supplier_category"));
        assertEquals(4, count("SELECT COUNT(*) FROM scm_supplier_qualification"));
        assertEquals(4, count("SELECT COUNT(*) FROM scm_supplier_evaluation"));

        assertEquals(4, count("SELECT COUNT(*) FROM scm_purchase_requisition"));
        assertEquals(5, count("SELECT COUNT(*) FROM scm_purchase_requisition_line"));
        assertEquals(2, count("SELECT COUNT(*) FROM scm_purchase_rfq"));
        assertEquals(3, count("SELECT COUNT(*) FROM scm_purchase_quote"));
        assertEquals(5, count("SELECT COUNT(*) FROM scm_purchase_quote_line"));
        assertEquals(4, count("SELECT COUNT(*) FROM scm_purchase_order"));
        assertEquals(5, count("SELECT COUNT(*) FROM scm_purchase_order_line"));
        assertEquals(4, count("SELECT COUNT(*) FROM scm_goods_receipt"));
        assertEquals(5, count("SELECT COUNT(*) FROM scm_goods_receipt_line"));
        assertEquals(5, count("SELECT COUNT(*) FROM scm_price_library"));

        assertEquals(3, count("SELECT COUNT(*) FROM scm_warehouse"));
        assertEquals(4, count("SELECT COUNT(*) FROM scm_location"));
        assertEquals(7, count("SELECT COUNT(*) FROM scm_material"));
        assertEquals(8, count("SELECT COUNT(*) FROM scm_stock"));
        assertEquals(6, count("SELECT COUNT(*) FROM scm_stock_movement"));
        assertEquals(2, count("SELECT COUNT(*) FROM scm_stocktake"));
        assertEquals(4, count("SELECT COUNT(*) FROM scm_stocktake_line"));
        assertEquals(2, count("SELECT COUNT(*) FROM scm_stock_alert"));
    }

    @Test
    void seedStatusDistributionMatchesBusinessScenarios() {
        assertEquals(3, count("SELECT COUNT(*) FROM scm_supplier WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'APPROVED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM scm_supplier WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'PENDING'"));
        assertEquals(1, count("SELECT COUNT(*) FROM scm_supplier WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'FROZEN'"));
        assertEquals(1, count("SELECT COUNT(*) FROM scm_supplier WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'BLACKLISTED'"));

        assertEquals(2, count("SELECT COUNT(*) FROM scm_purchase_order"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'PARTIALLY_RECEIVED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM scm_purchase_order"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'APPROVED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM scm_stocktake"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'ADJUSTED'"));
        assertEquals(2, count("SELECT COUNT(*) FROM scm_stock_alert WHERE status = 'ACTIVE'"));

        BigDecimal quantity = jdbc.queryForObject("SELECT quantity FROM scm_stock WHERE id = 'stk_demo_001'",
                BigDecimal.class);
        assertEquals(0, new BigDecimal("498.0000").compareTo(quantity));
        BigDecimal avgCost = jdbc.queryForObject(
                "SELECT total_score FROM scm_supplier_evaluation WHERE id = 'supe_demo_001'",
                BigDecimal.class);
        assertEquals(0, new BigDecimal("88.90").compareTo(avgCost));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
