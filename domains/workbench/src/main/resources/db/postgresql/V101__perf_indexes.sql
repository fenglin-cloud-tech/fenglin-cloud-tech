-- P3 性能：工作台统计与列表索引
--
-- 背景（压测证据）：/api/workbench/summary 与 /api/workbench/todos 每次请求都会执行
--   SELECT status, COUNT(*) FROM wb_todo WHERE tenant_id = ? GROUP BY status
--   SELECT COUNT(*) FROM wb_todo WHERE tenant_id = ? AND unread = TRUE
--   SELECT type, COUNT(*) FROM wb_todo WHERE tenant_id = ? AND status='PENDING' GROUP BY type
--   SELECT category, COUNT(*) FROM wb_message WHERE tenant_id = ? GROUP BY category
--   SELECT COUNT(*) FROM wb_message WHERE tenant_id = ? AND is_read = FALSE
-- 5 万待办 / 5 万消息规模下均为全表顺序扫描（EXPLAIN 显示 Seq Scan, cost≈3000）。
CREATE INDEX IF NOT EXISTS idx_wb_todo_tenant_status
    ON wb_todo (tenant_id, status);
-- 未读统计走部分索引，只覆盖 unread 行
CREATE INDEX IF NOT EXISTS idx_wb_todo_tenant_unread
    ON wb_todo (tenant_id) WHERE unread;
CREATE INDEX IF NOT EXISTS idx_wb_todo_tenant_type_status
    ON wb_todo (tenant_id, type, status);

CREATE INDEX IF NOT EXISTS idx_wb_message_tenant_read
    ON wb_message (tenant_id, is_read);
CREATE INDEX IF NOT EXISTS idx_wb_message_tenant_category
    ON wb_message (tenant_id, category);
