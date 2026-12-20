package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 客户域租户表 RLS 迁移契约：客户主数据、订单与履约、会员与营销、售后服务与工单、
 * 渠道与经销全部业务表均按租户启用并强制行级安全。
 */
class CrmRlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllCrmTables() throws Exception {
        String sql = read("/db/postgresql/V100__crm_rls.sql")
                + read("/db/postgresql/V101__crm_order_member_rls.sql")
                + read("/db/postgresql/V102__crm_service_channel_rls.sql")
                + read("/db/postgresql/V103__crm_retail_rls.sql");

        for (String table : new String[]{"crm_account", "crm_contact", "crm_activity",
                "crm_account_invoice_snapshot", "crm_account_order_snapshot", "crm_lead",
                "crm_opportunity", "crm_quote", "crm_quote_line", "crm_sales_contract",
                "crm_contract_term", "crm_contract_installment", "crm_sales_order",
                "crm_sales_order_line", "crm_order_shipment", "crm_order_shipment_line",
                "crm_order_return", "crm_order_return_line", "crm_order_payment",
                "crm_order_invoice", "crm_member_level", "crm_member",
                "crm_member_points_ledger", "crm_coupon", "crm_member_segment", "crm_campaign",
                "crm_campaign_member", "crm_campaign_metric", "crm_marketing_event",
                "crm_service_engineer", "crm_service_contract", "crm_service_maintenance_plan",
                "crm_service_request", "crm_service_request_log", "crm_service_part_usage",
                "crm_service_follow_up", "crm_channel_dealer", "crm_channel_policy",
                "crm_channel_policy_price", "crm_channel_rebate_rule",
                "crm_channel_rebate_settlement", "crm_channel_order",
                "crm_channel_inventory_report", "crm_retail_store", "crm_retail_register",
                "crm_pos_shift", "crm_pos_order", "crm_pos_order_line", "crm_pos_payment",
                "crm_pos_refund", "crm_pos_refund_line", "crm_pos_dayclose",
                "crm_promo_campaign", "crm_promo_rule", "crm_promo_allocation",
                "crm_price_calc_log", "crm_omni_channel", "crm_omni_order",
                "crm_omni_order_line", "crm_omni_split", "crm_omni_fulfillment",
                "crm_omni_fulfillment_line", "crm_omni_pickup", "crm_retail_inventory",
                "crm_retail_inventory_recon", "crm_retail_inventory_recon_line"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    private String read(String path) throws Exception {
        try (var stream = getClass().getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
