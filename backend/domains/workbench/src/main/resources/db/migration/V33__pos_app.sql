-- P13 集成：零售 POS 套件进入应用中心，补一个与 frontend/apps/pos 微应用同名的清单入口。
-- 入口 /apps/pos?tab=pos|promo|omni|stock（收银台 / 促销与分摊 / 全渠道履约 / 门店库存，pos 为收银台别名）。
-- 套件安装后由 SuiteUnits 物化的单元级应用（fl-crm-pos / fl-crm-omni / fl-crm-promo）
-- 由工作台清单接管到同一微应用路由；本迁移只保证默认租户开箱可见零售收银入口。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, a.brand, a.domain, a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-20 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-pos' AS app_id, '丰麟云零售·门店收银' AS name, '丰麟云零售' AS brand,
           'CRM' AS domain,
           '门店与收银台开班交班、扫码开单与聚合支付、退货冲正与日结、促销叠加与分摊、全渠道订单接入与门店库存对账' AS description,
           '/apps/pos?tab=pos' AS entry_path, 123 AS sort_order
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-20 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-pos' AS app_id
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
