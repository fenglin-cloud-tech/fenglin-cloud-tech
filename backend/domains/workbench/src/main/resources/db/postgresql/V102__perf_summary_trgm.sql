-- 门禁 4：工作台首页聚合与关键字检索索引
--
-- 背景（docs/perf/10 §4.3）：待办/消息列表的关键字过滤是
--   LOWER(title) LIKE '%kw%' OR LOWER(summary) LIKE ...  （前导通配，B-Tree 完全无效）
-- 5 万行规模下每次计数都是全表扫描；pg_trgm 的 GIN 索引可让前导通配走索引。
-- 扩展不一定随数据库预装，这里用 DO 块降级：装不上扩展时跳过，查询仍正确（只是没走索引）。

DO $$
BEGIN
    BEGIN
        CREATE EXTENSION IF NOT EXISTS pg_trgm;
    EXCEPTION WHEN OTHERS THEN
        RAISE NOTICE 'pg_trgm 不可用，跳过 trgm 索引：%', SQLERRM;
    END;

    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pg_trgm') THEN
        CREATE INDEX IF NOT EXISTS idx_wb_todo_title_trgm
            ON wb_todo USING gin (LOWER(title) gin_trgm_ops);
        CREATE INDEX IF NOT EXISTS idx_wb_todo_summary_trgm
            ON wb_todo USING gin (LOWER(COALESCE(summary, '')) gin_trgm_ops);
        CREATE INDEX IF NOT EXISTS idx_wb_todo_applicant_trgm
            ON wb_todo USING gin (LOWER(applicant) gin_trgm_ops);
        CREATE INDEX IF NOT EXISTS idx_wb_todo_source_app_trgm
            ON wb_todo USING gin (LOWER(source_app_name) gin_trgm_ops);
        CREATE INDEX IF NOT EXISTS idx_wb_message_title_trgm
            ON wb_message USING gin (LOWER(title) gin_trgm_ops);
        CREATE INDEX IF NOT EXISTS idx_wb_message_body_trgm
            ON wb_message USING gin (LOWER(COALESCE(body, '')) gin_trgm_ops);
    END IF;
END $$;

-- 列表排序：ORDER BY submitted_at DESC, id DESC（原索引只有 tenant_id/status）
CREATE INDEX IF NOT EXISTS idx_wb_todo_tenant_submitted
    ON wb_todo (tenant_id, submitted_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_wb_message_tenant_created
    ON wb_message (tenant_id, created_at DESC, id DESC);
