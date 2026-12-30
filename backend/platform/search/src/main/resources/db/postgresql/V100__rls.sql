-- PostgreSQL 行级安全：索引文档、索引任务、查询统计、联想热词、幂等与死信按租户隔离。
-- 与业务层强制的 tenant_id = ? 形成双保险；即使应用层过滤被关闭，跨租户读取仍为 0 行。
-- 平台级索引任务 tenant_id 为空时仅平台运维可见（策略允许 NULL 行，但租户会话仍受 USING 约束）。
-- 回滚说明：可逆（DROP POLICY / DISABLE ROW LEVEL SECURITY）。

ALTER TABLE search_document ENABLE ROW LEVEL SECURITY;
ALTER TABLE search_document FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_search_document_tenant ON search_document;
CREATE POLICY p_search_document_tenant ON search_document
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE search_index_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE search_index_task FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_search_index_task_tenant ON search_index_task;
CREATE POLICY p_search_index_task_tenant ON search_index_task
    USING (tenant_id IS NULL OR tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id IS NULL OR tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE search_query_stat ENABLE ROW LEVEL SECURITY;
ALTER TABLE search_query_stat FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_search_query_stat_tenant ON search_query_stat;
CREATE POLICY p_search_query_stat_tenant ON search_query_stat
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE search_suggest_term ENABLE ROW LEVEL SECURITY;
ALTER TABLE search_suggest_term FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_search_suggest_term_tenant ON search_suggest_term;
CREATE POLICY p_search_suggest_term_tenant ON search_suggest_term
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE search_idempotency ENABLE ROW LEVEL SECURITY;
ALTER TABLE search_idempotency FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_search_idempotency_tenant ON search_idempotency;
CREATE POLICY p_search_idempotency_tenant ON search_idempotency
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE search_dlq_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE search_dlq_event FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_search_dlq_event_tenant ON search_dlq_event;
CREATE POLICY p_search_dlq_event_tenant ON search_dlq_event
    USING (tenant_id IS NULL OR tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id IS NULL OR tenant_id = current_setting('app.tenant_id', true));
