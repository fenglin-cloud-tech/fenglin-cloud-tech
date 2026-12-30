-- 项目三单元上线：立项与计划、执行与工时、成本与收入。
-- 原「丰麟云项目」占位改为三个统一入口，均归属丰麟云项目微应用，
-- 前端按 tab 切换：/apps/pm?tab=project|execution|finance。应用标识 fl-prj 保持不变。

UPDATE wb_app
SET name = '丰麟云项目', description = '立项与计划、执行与工时、成本与收入全流程管理',
    availability = 'READY', entry_path = '/apps/pm?tab=project', sort_order = 59
WHERE app_id = 'fl-prj';

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云项目', 'PRJ', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-pm-project' AS app_id, '立项与计划' AS name,
           '项目立项与审批、项目章程、WBS/任务、里程碑与依赖、基线、资源计划与项目预算' AS description,
           '/apps/pm?tab=project' AS entry_path, 60 AS sort_order
    UNION ALL
    SELECT 'fl-pm-execution', '执行与工时',
           '任务状态与进度、工时填报与审批、问题/风险登记、变更请求',
           '/apps/pm?tab=execution', 61
    UNION ALL
    SELECT 'fl-pm-finance', '成本与收入',
           '工时费率归集人工成本、费用/采购成本、里程碑与完工百分比收入、开票计划、项目损益与毛利率',
           '/apps/pm?tab=finance', 62
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-prj' AS app_id
    UNION ALL
    SELECT 'fl-pm-project'
    UNION ALL
    SELECT 'fl-pm-execution'
    UNION ALL
    SELECT 'fl-pm-finance'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
