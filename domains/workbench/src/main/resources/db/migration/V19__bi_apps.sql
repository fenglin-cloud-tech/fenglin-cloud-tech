-- 数据域三单元上线：经营分析驾驶舱、自助分析与报表、指标与数据资产。
-- 原「丰麟云数据」占位改为三个统一入口，均归属丰麟云数据微应用，
-- 前端按 tab 切换：/apps/bi?tab=dashboard|analysis|metric。应用标识 fl-bi 保持不变。

UPDATE wb_app
SET name = '经营分析驾驶舱', description = '经营总览 KPI 卡片与图表组件、布局筛选、刷新与发布版本',
    availability = 'READY', entry_path = '/apps/bi?tab=dashboard'
WHERE app_id = 'fl-bi';

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云数据', 'BIA', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-bi-analysis' AS app_id, '自助分析与报表' AS name,
           '数据集与语义层、维度/度量查询构建、保存报表、CSV 导出与订阅定时报表' AS description,
           '/apps/bi?tab=analysis' AS entry_path, 91 AS sort_order
    UNION ALL
    SELECT 'fl-bi-metric', '指标与数据资产',
           '指标目录与口径版本、指标血缘、数据资产台账、质量规则与业务术语表',
           '/apps/bi?tab=metric', 92
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-bi' AS app_id
    UNION ALL
    SELECT 'fl-bi-analysis'
    UNION ALL
    SELECT 'fl-bi-metric'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
