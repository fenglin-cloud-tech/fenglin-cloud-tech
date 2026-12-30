-- 固定资产上线：原「丰麟云资产」占位改为「固定资产」，入口指向 /apps/eam。
-- 应用标识 fl-asset 保持不变，避免订阅记录与前端路由失效。

UPDATE wb_app
SET name = '固定资产', description = '固定资产台账、折旧、盘点与处置',
    availability = 'READY', entry_path = '/apps/eam'
WHERE app_id = 'fl-asset';

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at, last_used_at)
SELECT a.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM wb_app a
WHERE a.app_id = 'fl-asset'
  AND NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = a.tenant_id AND s.app_id = a.app_id);
