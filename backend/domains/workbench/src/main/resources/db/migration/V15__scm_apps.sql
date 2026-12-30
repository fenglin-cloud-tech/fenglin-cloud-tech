-- 供应链三单元上线：供应商管理、采购管理、库存与仓储。
-- 原「丰麟云供应链」占位改为三个统一入口，均归属丰麟云供应链微应用，
-- 前端按 tab 切换：/apps/scm?tab=supplier|purchase|inventory。应用标识 fl-scm 保持不变。

UPDATE wb_app
SET name = '丰麟云供应链', description = '供应商管理、采购寻源、采购订单、库存与仓储作业',
    availability = 'READY', entry_path = '/apps/scm?tab=supplier'
WHERE app_id = 'fl-scm';

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云供应链', 'SCM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-scm-supplier' AS app_id, '供应商管理' AS name,
           '供应商主数据、准入审核、冻结与黑名单、资质附件、绩效评估与评级' AS description,
           '/apps/scm?tab=supplier' AS entry_path, 40 AS sort_order
    UNION ALL
    SELECT 'fl-scm-purchase', '采购管理',
           '请购、询价比价、采购订单、收货与退货、价格库与历史价、合同关联',
           '/apps/scm?tab=purchase', 41
    UNION ALL
    SELECT 'fl-scm-inventory', '库存与仓储',
           '仓库库位、物料批次、出入库、调拨、预留、盘点与差异调整、安全库存预警、移动加权平均成本',
           '/apps/scm?tab=inventory', 42
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-scm' AS app_id
    UNION ALL
    SELECT 'fl-scm-supplier'
    UNION ALL
    SELECT 'fl-scm-purchase'
    UNION ALL
    SELECT 'fl-scm-inventory'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
