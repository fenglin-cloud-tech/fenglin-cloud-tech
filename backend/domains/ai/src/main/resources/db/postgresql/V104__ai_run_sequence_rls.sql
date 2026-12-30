-- PostgreSQL 行级安全：预测取号序列同样按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与 V100 一致。

ALTER TABLE ai_run_sequence ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_run_sequence FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_run_sequence_tenant ON ai_run_sequence;
CREATE POLICY p_ai_run_sequence_tenant ON ai_run_sequence
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
