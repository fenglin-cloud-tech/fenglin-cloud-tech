-- 协同办公行政服务（FL-OAC-03）上线：应用中心新增「行政服务」入口，
-- 归属丰麟云协同微应用，前端按 tab 切换：/apps/oac?tab=admin。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云协同', 'OAC', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-19 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-oac-admin' AS app_id, '行政服务' AS name,
           '用车申请与派车、访客与门禁、办公用品领用与出库、食堂订餐与餐补、宿舍分配、行政费用与报销归集、行政服务台' AS description,
           '/apps/oac?tab=admin' AS entry_path, 95 AS sort_order
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, 'fl-oac-admin', 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-19 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = 'fl-oac-admin');
