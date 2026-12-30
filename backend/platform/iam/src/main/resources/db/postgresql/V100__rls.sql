-- PostgreSQL 行级安全（RLS）：身份平面表 tenant_membership 的双保险。
-- app.tenant_id / app.user_id / app.platform_admin 由 fl-rls 在连接获取时注入。
-- 未选择租户时（登录前）只允许读取本人成员关系；选择租户后仅允许该租户数据。

ALTER TABLE tenant_membership ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_membership FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_tenant_membership_access ON tenant_membership;
CREATE POLICY p_tenant_membership_access ON tenant_membership
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND user_id = current_setting('app.user_id', true))
    )
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
