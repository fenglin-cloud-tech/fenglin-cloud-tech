-- PostgreSQL 行级安全：客户域全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE crm_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_account FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_account_tenant ON crm_account;
CREATE POLICY p_crm_account_tenant ON crm_account
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_contact ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_contact FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_contact_tenant ON crm_contact;
CREATE POLICY p_crm_contact_tenant ON crm_contact
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_activity ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_activity FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_activity_tenant ON crm_activity;
CREATE POLICY p_crm_activity_tenant ON crm_activity
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_account_invoice_snapshot ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_account_invoice_snapshot FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_account_invoice_snapshot_tenant ON crm_account_invoice_snapshot;
CREATE POLICY p_crm_account_invoice_snapshot_tenant ON crm_account_invoice_snapshot
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_account_order_snapshot ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_account_order_snapshot FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_account_order_snapshot_tenant ON crm_account_order_snapshot;
CREATE POLICY p_crm_account_order_snapshot_tenant ON crm_account_order_snapshot
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_lead ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_lead FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_lead_tenant ON crm_lead;
CREATE POLICY p_crm_lead_tenant ON crm_lead
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_opportunity ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_opportunity FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_opportunity_tenant ON crm_opportunity;
CREATE POLICY p_crm_opportunity_tenant ON crm_opportunity
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_quote ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_quote FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_quote_tenant ON crm_quote;
CREATE POLICY p_crm_quote_tenant ON crm_quote
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_quote_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_quote_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_quote_line_tenant ON crm_quote_line;
CREATE POLICY p_crm_quote_line_tenant ON crm_quote_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_sales_contract ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_sales_contract FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_sales_contract_tenant ON crm_sales_contract;
CREATE POLICY p_crm_sales_contract_tenant ON crm_sales_contract
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_contract_term ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_contract_term FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_contract_term_tenant ON crm_contract_term;
CREATE POLICY p_crm_contract_term_tenant ON crm_contract_term
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_contract_installment ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_contract_installment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_contract_installment_tenant ON crm_contract_installment;
CREATE POLICY p_crm_contract_installment_tenant ON crm_contract_installment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
