-- 门禁 3：报销单分页列表索引
--
-- 背景（docs/perf/10 §5.1）：/api/expense/reports 原无分页，5 万行时 100 VU 打满连接；
-- 改为 LIMIT/OFFSET 后，列表按 (tenant_id, submitted_at DESC, id DESC) 取首页，
-- 计数按 tenant_id + 可选 status 过滤。
CREATE INDEX IF NOT EXISTS idx_expense_report_tenant_submitted
    ON expense_report (tenant_id, submitted_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_expense_report_tenant_status_submitted
    ON expense_report (tenant_id, status, submitted_at DESC, id DESC);
