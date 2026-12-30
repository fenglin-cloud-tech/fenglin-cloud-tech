-- PostgreSQL 行级安全：法务与诉讼（GRC-02）、内控与审计（GRC-03）全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE grc_legal_law_firm ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_law_firm FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_law_firm_tenant ON grc_legal_law_firm;
CREATE POLICY p_grc_legal_law_firm_tenant ON grc_legal_law_firm
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_lawyer ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_lawyer FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_lawyer_tenant ON grc_legal_lawyer;
CREATE POLICY p_grc_legal_lawyer_tenant ON grc_legal_lawyer
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_case ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_case FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_case_tenant ON grc_legal_case;
CREATE POLICY p_grc_legal_case_tenant ON grc_legal_case
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_case_stage ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_case_stage FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_case_stage_tenant ON grc_legal_case_stage;
CREATE POLICY p_grc_legal_case_stage_tenant ON grc_legal_case_stage
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_fee ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_fee FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_fee_tenant ON grc_legal_fee;
CREATE POLICY p_grc_legal_fee_tenant ON grc_legal_fee
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_recovery ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_recovery FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_recovery_tenant ON grc_legal_recovery;
CREATE POLICY p_grc_legal_recovery_tenant ON grc_legal_recovery
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_consultation ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_consultation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_consultation_tenant ON grc_legal_consultation;
CREATE POLICY p_grc_legal_consultation_tenant ON grc_legal_consultation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_ip_asset ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_ip_asset FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_ip_asset_tenant ON grc_legal_ip_asset;
CREATE POLICY p_grc_legal_ip_asset_tenant ON grc_legal_ip_asset
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_legal_risk ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_legal_risk FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_legal_risk_tenant ON grc_legal_risk;
CREATE POLICY p_grc_legal_risk_tenant ON grc_legal_risk
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_risk ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_risk FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_risk_tenant ON grc_audit_risk;
CREATE POLICY p_grc_audit_risk_tenant ON grc_audit_risk
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_process ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_process FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_process_tenant ON grc_audit_process;
CREATE POLICY p_grc_audit_process_tenant ON grc_audit_process
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_control_point ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_control_point FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_control_point_tenant ON grc_audit_control_point;
CREATE POLICY p_grc_audit_control_point_tenant ON grc_audit_control_point
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_plan_tenant ON grc_audit_plan;
CREATE POLICY p_grc_audit_plan_tenant ON grc_audit_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_project ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_project FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_project_tenant ON grc_audit_project;
CREATE POLICY p_grc_audit_project_tenant ON grc_audit_project
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_workpaper ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_workpaper FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_workpaper_tenant ON grc_audit_workpaper;
CREATE POLICY p_grc_audit_workpaper_tenant ON grc_audit_workpaper
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_finding ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_finding FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_finding_tenant ON grc_audit_finding;
CREATE POLICY p_grc_audit_finding_tenant ON grc_audit_finding
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_rectification ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_rectification FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_rectification_tenant ON grc_audit_rectification;
CREATE POLICY p_grc_audit_rectification_tenant ON grc_audit_rectification
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_report FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_report_tenant ON grc_audit_report;
CREATE POLICY p_grc_audit_report_tenant ON grc_audit_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE grc_audit_investigation ENABLE ROW LEVEL SECURITY;
ALTER TABLE grc_audit_investigation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_grc_audit_investigation_tenant ON grc_audit_investigation;
CREATE POLICY p_grc_audit_investigation_tenant ON grc_audit_investigation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
