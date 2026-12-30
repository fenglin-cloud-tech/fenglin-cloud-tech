-- 资产域 P2 批次三「设施与空间」上线：归属丰麟云资产微应用，入口 /apps/eam?tab=facility。
-- 前端按 tab 切换固定资产（默认）与设施与空间。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云资产', 'AST', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-19 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-eam-facility' AS app_id, '设施与空间' AS name,
           '楼宇楼层与房间台账、工位分配与占用率、会议室预约与冲突校验、门禁权限与通行记录、访客预约与登记放行、能耗抄表与分摊、物业工单' AS description,
           '/apps/eam?tab=facility' AS entry_path, 101 AS sort_order
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x
                  WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-19 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (SELECT 'fl-eam-facility' AS app_id) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
