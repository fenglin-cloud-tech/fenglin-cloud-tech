-- 应收与收入、应付与结算应用上线：在「财务会计」之外新增两个统一入口，
-- 均归属丰麟云财务微应用，前端按 tab 切换：/apps/fin?tab=ar 与 /apps/fin?tab=ap。
-- 其他应用保持不变。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云财务', 'FIN', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-fin-ar' AS app_id, '应收与收入' AS name,
           '销售发票、收入确认、收款核销、账龄与信用额度、催收提醒' AS description,
           '/apps/fin?tab=ar' AS entry_path, 34 AS sort_order
    UNION ALL
    SELECT 'fl-fin-ap', '应付与结算',
           '采购发票、付款核销、账龄与预付款',
           '/apps/fin?tab=ap', 35
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-fin-ar' AS app_id
    UNION ALL
    SELECT 'fl-fin-ap'
) a;
