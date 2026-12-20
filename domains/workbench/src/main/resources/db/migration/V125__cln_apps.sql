-- 医疗门诊（垂直行业域 CLN）接入统一工作台应用清单：/apps/cln，页签
-- overview|patient|registration|visit|emr|results|charge|insurance。
-- 单元归属留空：医疗为垂直行业套件（CLN-V01/V02a/V02b/V03），未纳入 47 个平台单元矩阵，
-- unit_code 为 NULL 时应用中心不按订阅单元裁剪，与制造域 fl-mom 口径一致。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云医疗', 'CLN', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-20 12:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-cln' AS app_id, '丰麟云医疗·门诊诊疗' AS name,
           '患者主索引与查重合并、号源与挂号、签到分诊叫号、医嘱与门诊病历、检验影像、医疗收费与医保结算'
           AS description, '/apps/cln?tab=overview' AS entry_path, 130 AS sort_order
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-20 12:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (SELECT 'fl-cln' AS app_id) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
