-- PostgreSQL 行级安全：商旅与差旅、资金与银企、集团合并按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与 V100 / V101 / V102 保持一致。

ALTER TABLE fin_travel_standard ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_travel_standard FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_travel_standard_tenant ON fin_travel_standard;
CREATE POLICY p_fin_travel_standard_tenant ON fin_travel_standard
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_travel_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_travel_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_travel_request_tenant ON fin_travel_request;
CREATE POLICY p_fin_travel_request_tenant ON fin_travel_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_travel_agreement ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_travel_agreement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_travel_agreement_tenant ON fin_travel_agreement;
CREATE POLICY p_fin_travel_agreement_tenant ON fin_travel_agreement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_travel_booking ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_travel_booking FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_travel_booking_tenant ON fin_travel_booking;
CREATE POLICY p_fin_travel_booking_tenant ON fin_travel_booking
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_travel_statement ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_travel_statement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_travel_statement_tenant ON fin_travel_statement;
CREATE POLICY p_fin_travel_statement_tenant ON fin_travel_statement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_travel_statement_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_travel_statement_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_travel_statement_line_tenant ON fin_travel_statement_line;
CREATE POLICY p_fin_travel_statement_line_tenant ON fin_travel_statement_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_travel_expense_pending ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_travel_expense_pending FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_travel_expense_pending_tenant ON fin_travel_expense_pending;
CREATE POLICY p_fin_travel_expense_pending_tenant ON fin_travel_expense_pending
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_bank_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_bank_account FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_bank_account_tenant ON fin_bank_account;
CREATE POLICY p_fin_bank_account_tenant ON fin_bank_account
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_fund_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_fund_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_fund_plan_tenant ON fin_fund_plan;
CREATE POLICY p_fin_fund_plan_tenant ON fin_fund_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_fund_plan_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_fund_plan_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_fund_plan_item_tenant ON fin_fund_plan_item;
CREATE POLICY p_fin_fund_plan_item_tenant ON fin_fund_plan_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_payment_instruction ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_payment_instruction FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_payment_instruction_tenant ON fin_payment_instruction;
CREATE POLICY p_fin_payment_instruction_tenant ON fin_payment_instruction
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_cash_pool ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_cash_pool FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_cash_pool_tenant ON fin_cash_pool;
CREATE POLICY p_fin_cash_pool_tenant ON fin_cash_pool
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_cash_pool_member ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_cash_pool_member FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_cash_pool_member_tenant ON fin_cash_pool_member;
CREATE POLICY p_fin_cash_pool_member_tenant ON fin_cash_pool_member
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_cash_sweep ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_cash_sweep FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_cash_sweep_tenant ON fin_cash_sweep;
CREATE POLICY p_fin_cash_sweep_tenant ON fin_cash_sweep
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_bill ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_bill FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_bill_tenant ON fin_bill;
CREATE POLICY p_fin_bill_tenant ON fin_bill
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_group_entity ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_group_entity FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_group_entity_tenant ON fin_group_entity;
CREATE POLICY p_fin_group_entity_tenant ON fin_group_entity
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_entity_figure ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_entity_figure FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_entity_figure_tenant ON fin_entity_figure;
CREATE POLICY p_fin_entity_figure_tenant ON fin_entity_figure
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_internal_transaction ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_internal_transaction FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_internal_transaction_tenant ON fin_internal_transaction;
CREATE POLICY p_fin_internal_transaction_tenant ON fin_internal_transaction
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_internal_reconciliation ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_internal_reconciliation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_internal_reconciliation_tenant ON fin_internal_reconciliation;
CREATE POLICY p_fin_internal_reconciliation_tenant ON fin_internal_reconciliation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_elimination_entry ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_elimination_entry FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_elimination_entry_tenant ON fin_elimination_entry;
CREATE POLICY p_fin_elimination_entry_tenant ON fin_elimination_entry
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_consolidation_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_consolidation_run FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_consolidation_run_tenant ON fin_consolidation_run;
CREATE POLICY p_fin_consolidation_run_tenant ON fin_consolidation_run
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_consolidation_statement ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_consolidation_statement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_consolidation_statement_tenant ON fin_consolidation_statement;
CREATE POLICY p_fin_consolidation_statement_tenant ON fin_consolidation_statement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
