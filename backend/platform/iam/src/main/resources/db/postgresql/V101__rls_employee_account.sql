-- PostgreSQL 行级安全：员工账号绑定表按租户隔离。
ALTER TABLE iam_employee_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE iam_employee_account FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_iam_employee_account_tenant ON iam_employee_account;
CREATE POLICY p_iam_employee_account_tenant ON iam_employee_account
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
