-- PostgreSQL 行级安全：财务会计全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE fin_currency ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_currency FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_currency_tenant ON fin_currency;
CREATE POLICY p_fin_currency_tenant ON fin_currency
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_exchange_rate ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_exchange_rate FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_exchange_rate_tenant ON fin_exchange_rate;
CREATE POLICY p_fin_exchange_rate_tenant ON fin_exchange_rate
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_account FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_account_tenant ON fin_account;
CREATE POLICY p_fin_account_tenant ON fin_account
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_period ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_period FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_period_tenant ON fin_period;
CREATE POLICY p_fin_period_tenant ON fin_period
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_dimension ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_dimension FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_dimension_tenant ON fin_dimension;
CREATE POLICY p_fin_dimension_tenant ON fin_dimension
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_opening_balance ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_opening_balance FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_opening_balance_tenant ON fin_opening_balance;
CREATE POLICY p_fin_opening_balance_tenant ON fin_opening_balance
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_expense_category_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_expense_category_account FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_expense_category_account_tenant ON fin_expense_category_account;
CREATE POLICY p_fin_expense_category_account_tenant ON fin_expense_category_account
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_voucher ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_voucher FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_voucher_tenant ON fin_voucher;
CREATE POLICY p_fin_voucher_tenant ON fin_voucher
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_voucher_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_voucher_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_voucher_line_tenant ON fin_voucher_line;
CREATE POLICY p_fin_voucher_line_tenant ON fin_voucher_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
