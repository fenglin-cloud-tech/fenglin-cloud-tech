-- PostgreSQL 行级安全：待办动作日志、消息收件人/偏好/回执与内部写幂等表。
-- wb_todo / wb_message 已在 V100__rls.sql 启用；新增表沿用同一策略。
-- 回滚说明：可逆（DROP POLICY / DISABLE ROW LEVEL SECURITY）。

ALTER TABLE wb_todo_action_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_todo_action_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_todo_action_log_tenant ON wb_todo_action_log;
CREATE POLICY p_wb_todo_action_log_tenant ON wb_todo_action_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_message_recipient ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_message_recipient FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_message_recipient_tenant ON wb_message_recipient;
CREATE POLICY p_wb_message_recipient_tenant ON wb_message_recipient
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_message_preference ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_message_preference FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_message_preference_tenant ON wb_message_preference;
CREATE POLICY p_wb_message_preference_tenant ON wb_message_preference
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_message_receipt ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_message_receipt FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_message_receipt_tenant ON wb_message_receipt;
CREATE POLICY p_wb_message_receipt_tenant ON wb_message_receipt
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE wb_idempotency ENABLE ROW LEVEL SECURITY;
ALTER TABLE wb_idempotency FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_wb_idempotency_tenant ON wb_idempotency;
CREATE POLICY p_wb_idempotency_tenant ON wb_idempotency
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
