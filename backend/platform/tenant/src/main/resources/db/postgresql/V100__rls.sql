-- PostgreSQL 行级安全：租户注册表。
-- 已选择租户时只能看到本租户；未选择租户时仅平台管理员可全量读取（管理端租户清单）。

ALTER TABLE tenant ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_tenant_access ON tenant;
CREATE POLICY p_tenant_access ON tenant
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );
