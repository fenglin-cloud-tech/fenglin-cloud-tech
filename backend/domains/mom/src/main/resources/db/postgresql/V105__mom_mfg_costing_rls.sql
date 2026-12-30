-- PostgreSQL 行级安全：MOM-V01 制造成本核算扩展表。
-- 与 V100/V101 口径一致，对全部新表启用并强制 RLS，按 app.tenant_id 隔离。

ALTER TABLE mom_cost_standard ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_cost_standard FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_cost_standard_tenant ON mom_cost_standard;
CREATE POLICY p_mom_cost_standard_tenant ON mom_cost_standard
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_cost_standard_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_cost_standard_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_cost_standard_line_tenant ON mom_cost_standard_line;
CREATE POLICY p_mom_cost_standard_line_tenant ON mom_cost_standard_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_cost_collect ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_cost_collect FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_cost_collect_tenant ON mom_cost_collect;
CREATE POLICY p_mom_cost_collect_tenant ON mom_cost_collect
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_cost_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_cost_run FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_cost_run_tenant ON mom_cost_run;
CREATE POLICY p_mom_cost_run_tenant ON mom_cost_run
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_cost_settlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_cost_settlement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_cost_settlement_tenant ON mom_cost_settlement;
CREATE POLICY p_mom_cost_settlement_tenant ON mom_cost_settlement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_cost_variance ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_cost_variance FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_cost_variance_tenant ON mom_cost_variance;
CREATE POLICY p_mom_cost_variance_tenant ON mom_cost_variance
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_wip_balance ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_wip_balance FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_wip_balance_tenant ON mom_wip_balance;
CREATE POLICY p_mom_wip_balance_tenant ON mom_wip_balance
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
