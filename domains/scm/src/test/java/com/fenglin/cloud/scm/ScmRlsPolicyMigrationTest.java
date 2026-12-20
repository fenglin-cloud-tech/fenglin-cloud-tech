package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 供应链租户表 RLS 迁移契约：全部业务表均按租户启用并强制行级安全。
 */
class ScmRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllScmTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__scm_rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"scm_supplier_category", "scm_supplier",
                "scm_supplier_qualification", "scm_supplier_evaluation",
                "scm_purchase_requisition", "scm_purchase_requisition_line", "scm_purchase_rfq",
                "scm_purchase_quote", "scm_purchase_quote_line", "scm_purchase_order",
                "scm_purchase_order_line", "scm_goods_receipt", "scm_goods_receipt_line",
                "scm_price_library", "scm_warehouse", "scm_location", "scm_material", "scm_stock",
                "scm_stock_movement", "scm_stock_reservation", "scm_stocktake",
                "scm_stocktake_line", "scm_stock_alert"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
