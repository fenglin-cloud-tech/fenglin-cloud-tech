-- PostgreSQL 行级安全：组织人事全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE hcm_legal_entity ENABLE ROW LEVEL SECURITY;
ALTER TABLE hcm_legal_entity FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hcm_legal_entity_tenant ON hcm_legal_entity;
CREATE POLICY p_hcm_legal_entity_tenant ON hcm_legal_entity
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE hcm_department ENABLE ROW LEVEL SECURITY;
ALTER TABLE hcm_department FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hcm_department_tenant ON hcm_department;
CREATE POLICY p_hcm_department_tenant ON hcm_department
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE hcm_position ENABLE ROW LEVEL SECURITY;
ALTER TABLE hcm_position FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hcm_position_tenant ON hcm_position;
CREATE POLICY p_hcm_position_tenant ON hcm_position
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE hcm_employee ENABLE ROW LEVEL SECURITY;
ALTER TABLE hcm_employee FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hcm_employee_tenant ON hcm_employee;
CREATE POLICY p_hcm_employee_tenant ON hcm_employee
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE hcm_employment_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE hcm_employment_event FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hcm_employment_event_tenant ON hcm_employment_event;
CREATE POLICY p_hcm_employment_event_tenant ON hcm_employment_event
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE hcm_contract ENABLE ROW LEVEL SECURITY;
ALTER TABLE hcm_contract FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hcm_contract_tenant ON hcm_contract;
CREATE POLICY p_hcm_contract_tenant ON hcm_contract
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE hcm_headcount ENABLE ROW LEVEL SECURITY;
ALTER TABLE hcm_headcount FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hcm_headcount_tenant ON hcm_headcount;
CREATE POLICY p_hcm_headcount_tenant ON hcm_headcount
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
