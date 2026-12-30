-- 租户角色表 RLS（backend/platform/iam V121，必须晚于 V120 建表）。

ALTER TABLE iam_tenant_role ENABLE ROW LEVEL SECURITY;
ALTER TABLE iam_tenant_role FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_iam_tenant_role ON iam_tenant_role;
CREATE POLICY p_iam_tenant_role ON iam_tenant_role
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE iam_tenant_role_permission ENABLE ROW LEVEL SECURITY;
ALTER TABLE iam_tenant_role_permission FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_iam_tenant_role_permission ON iam_tenant_role_permission;
CREATE POLICY p_iam_tenant_role_permission ON iam_tenant_role_permission
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE iam_tenant_role_binding ENABLE ROW LEVEL SECURITY;
ALTER TABLE iam_tenant_role_binding FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_iam_tenant_role_binding ON iam_tenant_role_binding;
CREATE POLICY p_iam_tenant_role_binding ON iam_tenant_role_binding
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );
