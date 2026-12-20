-- PostgreSQL 行级安全：薪酬与个税全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE pay_salary_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_salary_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_salary_item_tenant ON pay_salary_item;
CREATE POLICY p_pay_salary_item_tenant ON pay_salary_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_salary_profile ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_salary_profile FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_salary_profile_tenant ON pay_salary_profile;
CREATE POLICY p_pay_salary_profile_tenant ON pay_salary_profile
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_social_config ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_social_config FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_social_config_tenant ON pay_social_config;
CREATE POLICY p_pay_social_config_tenant ON pay_social_config
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_special_deduction ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_special_deduction FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_special_deduction_tenant ON pay_special_deduction;
CREATE POLICY p_pay_special_deduction_tenant ON pay_special_deduction
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_payroll_batch ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_payroll_batch FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_payroll_batch_tenant ON pay_payroll_batch;
CREATE POLICY p_pay_payroll_batch_tenant ON pay_payroll_batch
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_payroll_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_payroll_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_payroll_item_tenant ON pay_payroll_item;
CREATE POLICY p_pay_payroll_item_tenant ON pay_payroll_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_tax_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_tax_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_tax_record_tenant ON pay_tax_record;
CREATE POLICY p_pay_tax_record_tenant ON pay_tax_record
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_payslip ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_payslip FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_payslip_tenant ON pay_payslip;
CREATE POLICY p_pay_payslip_tenant ON pay_payslip
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_bank_file ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_bank_file FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_bank_file_tenant ON pay_bank_file;
CREATE POLICY p_pay_bank_file_tenant ON pay_bank_file
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_approval ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_approval FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_approval_tenant ON pay_approval;
CREATE POLICY p_pay_approval_tenant ON pay_approval
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pay_attendance_snapshot ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_attendance_snapshot FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pay_attendance_snapshot_tenant ON pay_attendance_snapshot;
CREATE POLICY p_pay_attendance_snapshot_tenant ON pay_attendance_snapshot
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
