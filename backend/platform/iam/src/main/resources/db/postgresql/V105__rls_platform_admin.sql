-- 平台三员控制台的跨租户读取能力：仅当会话变量 app.platform_admin=true 时放行。
-- app.platform_admin 由 fl-rls 依据 JWT 中的平台角色写入，普通租户用户始终为 false，
-- 因此不削弱既有租户隔离（多条 permissive 策略按 OR 合并）。
DROP POLICY IF EXISTS p_tenant_membership_platform ON tenant_membership;
CREATE POLICY p_tenant_membership_platform ON tenant_membership
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');
