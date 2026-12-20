-- PostgreSQL 专属：全文检索 GIN 索引、任务状态与死信索引。
--
-- 中文分词不引入外部扩展（zhparser/pg_jieba 属于可选组件）：应用侧把标题/正文切为
-- 拉丁词 + 中文二元组写入 title_tokens，这里对 title_tokens/summary/body_text 建表达式 GIN，
-- 查询使用 to_tsvector('simple', ...) @@ plainto_tsquery('simple', ...)，零外部依赖。
-- 回滚说明：可逆（DROP INDEX），生产仅前滚。

CREATE INDEX IF NOT EXISTS idx_search_doc_fts ON search_document
    USING GIN (to_tsvector('simple',
        COALESCE(title_tokens, '') || ' ' || COALESCE(summary, '') || ' '
        || COALESCE(body_text, '')));

CREATE INDEX IF NOT EXISTS idx_search_task_running
    ON search_index_task (mode, status, created_at);

CREATE INDEX IF NOT EXISTS idx_search_dlq_created
    ON search_dlq_event (created_at);

CREATE INDEX IF NOT EXISTS idx_search_cursor_consumer
    ON search_sync_cursor (consumer, partition_no);
