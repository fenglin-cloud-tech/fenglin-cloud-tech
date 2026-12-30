-- P11 收尾：医疗健康套件进入应用中心，补一个与 frontend/apps/cln 微应用同名的清单入口。
-- 入口 /apps/cln?tab=patient|registration|visit|emr|results|charge|insurance。
-- 套件安装后由 SuiteUnits 物化的单元级应用（fl-cln-patient / fl-cln-registration /
-- fl-cln-visit / fl-cln-emr / fl-cln-web / fl-fin-medical / fl-fin-insurance）
-- 由工作台清单接管到同一微应用路由；本迁移只保证默认租户开箱可见医疗入口。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, a.brand, a.domain, a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-20 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-cln' AS app_id, '丰麟云临床·门诊工作站' AS name, '丰麟云临床' AS brand,
           'CLN' AS domain,
           '患者主索引、号源挂号、签到叫号、接诊病历、医疗收费与医保结算' AS description,
           '/apps/cln?tab=patient' AS entry_path, 122 AS sort_order
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-20 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-cln' AS app_id
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
