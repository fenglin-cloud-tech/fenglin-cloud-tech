-- PostgreSQL 行级安全：审计事件。
-- 租户上下文只能读取本租户；平台管理员（未选租户）可全量读取；
-- 系统级审计（tenant_id 为空）由内部 Outbox 中继以空租户上下文写入。

ALTER TABLE audit_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_event FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_audit_event_access ON audit_event;
CREATE POLICY p_audit_event_access ON audit_event
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
        OR (current_setting('app.tenant_id', true) = '' AND tenant_id IS NULL)
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = '' AND tenant_id IS NULL)
    );
