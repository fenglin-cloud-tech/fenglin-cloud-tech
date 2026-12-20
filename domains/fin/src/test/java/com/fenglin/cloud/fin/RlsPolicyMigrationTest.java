package com.fenglin.cloud.fin;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 财务会计租户表 RLS 迁移契约：科目、期间、凭证等全部业务表按租户隔离。
 */
class RlsPolicyMigrationTest {

    @Test
    void postgresMigrationEnablesRowLevelSecurityForAllFinTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V100__rls.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"fin_currency", "fin_exchange_rate", "fin_account",
                "fin_period", "fin_dimension", "fin_opening_balance",
                "fin_expense_category_account", "fin_voucher", "fin_voucher_line"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void postgresMigrationEnablesRowLevelSecurityForArapTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream("/db/postgresql/V101__rls_arap.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"fin_business_partner", "fin_ar_invoice",
                "fin_ar_receipt", "fin_ar_allocation", "fin_ar_dunning", "fin_ap_invoice",
                "fin_ap_payment", "fin_ap_allocation"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void postgresMigrationEnablesRowLevelSecurityForBudgetAndTaxTables() throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V102__rls_budget_tax.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"fin_budget", "fin_budget_item",
                "fin_budget_execution", "fin_budget_alert", "fin_tax_rate", "fin_tax_invoice",
                "fin_tax_verification", "fin_tax_summary", "fin_tax_payment", "fin_tax_ledger"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }

    @Test
    void postgresMigrationEnablesRowLevelSecurityForTravelTreasuryConsolidationTables()
            throws Exception {
        String sql;
        try (var stream = getClass().getResourceAsStream(
                "/db/postgresql/V103__rls_travel_treasury_consolidation.sql")) {
            sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        for (String table : new String[]{"fin_travel_standard", "fin_travel_request",
                "fin_travel_agreement", "fin_travel_booking", "fin_travel_statement",
                "fin_travel_statement_line", "fin_travel_expense_pending", "fin_bank_account",
                "fin_fund_plan", "fin_fund_plan_item", "fin_payment_instruction",
                "fin_cash_pool", "fin_cash_pool_member", "fin_cash_sweep", "fin_bill",
                "fin_group_entity", "fin_entity_figure", "fin_internal_transaction",
                "fin_internal_reconciliation", "fin_elimination_entry", "fin_consolidation_run",
                "fin_consolidation_statement"}) {
            assertTrue(sql.contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ALTER TABLE " + table + " FORCE ROW LEVEL SECURITY"), table);
            assertTrue(sql.contains("ON " + table), table);
        }
        assertTrue(sql.contains("current_setting('app.tenant_id', true)"), sql);
    }
}
