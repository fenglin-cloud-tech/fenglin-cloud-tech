-- 考勤与排班应用上线：在「组织人事」之外新增「考勤与排班」统一入口 /apps/hcm?tab=attendance。
-- 与组织人事共用人力微应用，前端按 tab 切换；其他应用保持不变。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, 'fl-hcm-att', '考勤与排班', '丰麟云人力', 'HCM',
       '班次排班、打卡、请假加班与月度考勤汇总', 'READY', '/apps/hcm?tab=attendance', 21,
       TIMESTAMP '2026-12-17 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at, last_used_at)
SELECT t.tenant_id, 'fl-hcm-att', 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-17 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;
