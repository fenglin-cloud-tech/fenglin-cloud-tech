-- 供应链第二批次两个单元上线：应用中心新增「物流与运输」「需求计划与补货」入口，
-- 均归属丰麟云供应链微应用，前端按 tab 切换：/apps/scm?tab=logistics|replenishment。
-- 域服务 fl-biz-scm（8094），表前缀 scm_carrier_* / scm_transport_* / scm_shipment_* /
-- scm_freight_* / scm_demand_* / scm_safety_* / scm_replenishment_* / scm_shortage_*，
-- 权限点 scm:logistics:read/write/settle、scm:replenish:read/write/run。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云供应链', 'SCM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-scm-logistics' AS app_id, '物流与运输' AS name,
           '承运商与线路、运输计划与配载、运单与轨迹、运费计算与结算对账、运输异常与赔付' AS description,
           '/apps/scm?tab=logistics' AS entry_path, 43 AS sort_order
    UNION ALL
    SELECT 'fl-scm-replenishment', '需求计划与补货',
           '需求预测（移动平均/指数平滑）与准确率回算、安全库存与服务水平、最小最大/再订货点补货策略、补货与调拨建议、缺料与齐套预警',
           '/apps/scm?tab=replenishment', 44
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-scm-logistics' AS app_id
    UNION ALL
    SELECT 'fl-scm-replenishment'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
