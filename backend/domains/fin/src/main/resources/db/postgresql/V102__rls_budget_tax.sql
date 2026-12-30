-- PostgreSQL 行级安全：全面预算与税务发票（预算、预算项、执行、预警、税率、发票、
-- 查验、汇总、缴款、台账）按租户隔离。与业务层 WHERE tenant_id = ? 形成双保险；
-- 策略与 V100__rls.sql / V101__rls_arap.sql 保持一致。

ALTER TABLE fin_budget ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_budget FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_budget_tenant ON fin_budget;
CREATE POLICY p_fin_budget_tenant ON fin_budget
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_budget_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_budget_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_budget_item_tenant ON fin_budget_item;
CREATE POLICY p_fin_budget_item_tenant ON fin_budget_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_budget_execution ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_budget_execution FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_budget_execution_tenant ON fin_budget_execution;
CREATE POLICY p_fin_budget_execution_tenant ON fin_budget_execution
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_budget_alert ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_budget_alert FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_budget_alert_tenant ON fin_budget_alert;
CREATE POLICY p_fin_budget_alert_tenant ON fin_budget_alert
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_tax_rate ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_tax_rate FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_tax_rate_tenant ON fin_tax_rate;
CREATE POLICY p_fin_tax_rate_tenant ON fin_tax_rate
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_tax_invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_tax_invoice FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_tax_invoice_tenant ON fin_tax_invoice;
CREATE POLICY p_fin_tax_invoice_tenant ON fin_tax_invoice
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_tax_verification ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_tax_verification FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_tax_verification_tenant ON fin_tax_verification;
CREATE POLICY p_fin_tax_verification_tenant ON fin_tax_verification
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_tax_summary ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_tax_summary FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_tax_summary_tenant ON fin_tax_summary;
CREATE POLICY p_fin_tax_summary_tenant ON fin_tax_summary
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_tax_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_tax_payment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_tax_payment_tenant ON fin_tax_payment;
CREATE POLICY p_fin_tax_payment_tenant ON fin_tax_payment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_tax_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_tax_ledger FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_tax_ledger_tenant ON fin_tax_ledger;
CREATE POLICY p_fin_tax_ledger_tenant ON fin_tax_ledger
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
