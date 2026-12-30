-- PostgreSQL 行级安全：统一待办、消息、应用注册表、订阅记录与跨应用动态。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与现有租户表保持一致。

ALTER TABLE wb_todo ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_todo FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_todo_tenant ON wb_todo;
CREATE POLICY p_wb_todo_tenant ON wb_todo
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_message ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_message FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_message_tenant ON wb_message;
CREATE POLICY p_wb_message_tenant ON wb_message
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_app ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_app FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_app_tenant ON wb_app;
CREATE POLICY p_wb_app_tenant ON wb_app
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_app_subscription ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_app_subscription FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_app_subscription_tenant ON wb_app_subscription;
CREATE POLICY p_wb_app_subscription_tenant ON wb_app_subscription
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_activity ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_activity FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_activity_tenant ON wb_activity;
CREATE POLICY p_wb_activity_tenant ON wb_activity
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
