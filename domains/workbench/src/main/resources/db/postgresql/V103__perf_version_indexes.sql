-- 门禁 4：首页/列表读缓存的数据版本探测索引
--
-- WorkbenchService 的统计与计数缓存以 (待办最大更新时间, 消息最大更新时间, 订阅数, 应用数)
-- 为版本键，每次读取都做一次版本探测。V101/V102 的索引覆盖不到 updated_at，
-- 这里补 (tenant_id, updated_at)，让探测退化为单次索引反向扫描（~0.1ms），
-- 而不是在 6 万行上做聚合。
CREATE INDEX IF NOT EXISTS idx_wb_todo_tenant_updated
    ON wb_todo (tenant_id, updated_at);

CREATE INDEX IF NOT EXISTS idx_wb_message_tenant_updated
    ON wb_message (tenant_id, updated_at);
