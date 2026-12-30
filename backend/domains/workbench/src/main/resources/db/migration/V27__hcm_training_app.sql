-- 培训与学习应用上线：在「组织人事」「考勤与排班」「招聘与人才」「绩效与目标」之外新增
-- 统一入口 /apps/hcm?tab=training，归属丰麟云人力微应用；其他应用保持不变。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, 'fl-hcm-training', '培训与学习', '丰麟云人力', 'HCM',
       '课程与课件、内外部讲师、计划预算、报名审批、班次排课、签到学时、考试题库、证书与合规完成率',
       'READY', '/apps/hcm?tab=training', 24, TIMESTAMP '2026-12-19 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
WHERE NOT EXISTS (SELECT 1 FROM wb_app x
                  WHERE x.tenant_id = t.tenant_id AND x.app_id = 'fl-hcm-training');

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, 'fl-hcm-training', 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-19 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = 'fl-hcm-training');
