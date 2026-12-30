-- 招聘与人才、绩效与目标应用上线：在「组织人事」「考勤与排班」之外新增两个统一入口，
-- 均归属丰麟云人力微应用，前端按 tab 切换：/apps/hcm?tab=recruit 与 /apps/hcm?tab=performance。
-- 其他应用保持不变。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云人力', 'HCM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-hcm-recruit' AS app_id, '招聘与人才' AS name,
           '招聘需求、候选人、面试、Offer 与候选人转员工' AS description,
           '/apps/hcm?tab=recruit' AS entry_path, 22 AS sort_order
    UNION ALL
    SELECT 'fl-hcm-perf', '绩效与目标',
           '绩效周期、目标与关键结果、自评上级评互评、校准与结果',
           '/apps/hcm?tab=performance', 23
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at, last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-hcm-recruit' AS app_id
    UNION ALL
    SELECT 'fl-hcm-perf'
) a;
