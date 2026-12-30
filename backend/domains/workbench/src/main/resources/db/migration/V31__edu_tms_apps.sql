-- P10 集成：教育（frontend/apps/edu + fl-biz-edu:8105）与物流运输（frontend/apps/tms + fl-biz-scm:8094）进入应用中心。
-- 教育入口 /apps/edu?tab=admission|student|academic；物流入口 /apps/tms?tab=order|dispatch|tracking|freight。
-- 套件安装后由 SuiteUnits 物化的单元级应用（fl-edu-* / fl-scm-tms-* / fl-scm-freight）由工作台清单接管到同一微应用路由。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, a.brand, a.domain, a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-20 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-edu' AS app_id, '丰麟云教育·招生学籍教务收费' AS name, '丰麟云教育' AS brand,
           'EDU' AS domain,
           '招生计划与报名审核、录取缴费与报到注册、学籍花名册与异动、课程与排课考务、账单出账与退费' AS description,
           '/apps/edu?tab=admission' AS entry_path, 120 AS sort_order
    UNION ALL
    SELECT 'fl-tms', '丰麟云物流·运输控制塔', '丰麟云物流', 'TMS',
           '运输订单、调度派车与出车、GPS 轨迹与温控、运费计费与对账',
           '/apps/tms?tab=order', 121
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-20 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-edu' AS app_id
    UNION ALL
    SELECT 'fl-tms'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
