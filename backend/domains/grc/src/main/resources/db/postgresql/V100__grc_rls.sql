-- PostgreSQL 行级安全：合同全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE grc_contract_type ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_type FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_type_tenant ON grc_contract_type;
CREATE POLICY p_grc_contract_type_tenant ON grc_contract_type
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract_template ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_template FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_template_tenant ON grc_contract_template;
CREATE POLICY p_grc_contract_template_tenant ON grc_contract_template
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_clause ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_clause FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_clause_tenant ON grc_clause;
CREATE POLICY p_grc_clause_tenant ON grc_clause
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_template_clause ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_template_clause FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_template_clause_tenant ON grc_template_clause;
CREATE POLICY p_grc_template_clause_tenant ON grc_template_clause
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_counterparty ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_counterparty FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_counterparty_tenant ON grc_counterparty;
CREATE POLICY p_grc_counterparty_tenant ON grc_counterparty
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_tenant ON grc_contract;
CREATE POLICY p_grc_contract_tenant ON grc_contract
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract_approval ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_approval FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_approval_tenant ON grc_contract_approval;
CREATE POLICY p_grc_contract_approval_tenant ON grc_contract_approval
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract_signature ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_signature FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_signature_tenant ON grc_contract_signature;
CREATE POLICY p_grc_contract_signature_tenant ON grc_contract_signature
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract_change ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_change FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_change_tenant ON grc_contract_change;
CREATE POLICY p_grc_contract_change_tenant ON grc_contract_change
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract_renewal ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_renewal FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_renewal_tenant ON grc_contract_renewal;
CREATE POLICY p_grc_contract_renewal_tenant ON grc_contract_renewal
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract_milestone ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_milestone FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_milestone_tenant ON grc_contract_milestone;
CREATE POLICY p_grc_contract_milestone_tenant ON grc_contract_milestone
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_contract_reminder ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_contract_reminder FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_contract_reminder_tenant ON grc_contract_reminder;
CREATE POLICY p_grc_contract_reminder_tenant ON grc_contract_reminder
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
