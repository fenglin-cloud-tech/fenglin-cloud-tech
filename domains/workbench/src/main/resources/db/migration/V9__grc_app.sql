-- 合同全生命周期上线：原「丰麟云合同」占位改为「合同全生命周期」，入口指向 /apps/grc。
-- 应用标识 fl-ctr 与订阅记录保持不变，避免前端路由与订阅关系失效。

UPDATE wb_app
SET name = '合同全生命周期', description = '合同起草、审批、签署、履约、变更、续签与归档',
    availability = 'READY', entry_path = '/apps/grc'
WHERE app_id = 'fl-ctr';
