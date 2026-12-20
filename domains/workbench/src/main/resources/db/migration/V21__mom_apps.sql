-- 制造域批次一上线：应用中心新增「工艺与 BOM」与「生产计划与排程」两个入口，
-- 均归属丰麟云制造微应用，前端按 tab 切换：/apps/mom?tab=bom|planning。
-- 制造域服务 fl-mom（8098），表前缀 mom_*，权限点 mom:bom:* 与 mom:plan:*。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云制造', 'MOM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-mom-bom' AS app_id, '工艺与 BOM' AS name,
           '物料与工厂/车间/工作中心主数据、多级 BOM 版本与替代料、工艺路线与工时定额、设计变更 ECN 审批生效' AS description,
           '/apps/mom?tab=bom' AS entry_path, 95 AS sort_order
    UNION ALL
    SELECT 'fl-mom-planning', '生产计划与排程',
           '主生产计划 MPS、MRP 逐层展开与净需求、产能负荷与 APS 排程、生产工单下达',
           '/apps/mom?tab=planning', 96
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-mom-bom' AS app_id
    UNION ALL
    SELECT 'fl-mom-planning'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
