-- 全面预算、税务与发票应用上线：在「财务会计」之外新增两个统一入口，
-- 均归属丰麟云财务微应用，前端按 tab 切换：/apps/fin?tab=budget 与 /apps/fin?tab=tax。
-- 其他应用保持不变。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云财务', 'FIN', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-fin-budget' AS app_id, '全面预算' AS name,
           '年度/季度/月度预算编制、版本审批、执行占用与实际、差异分析与预警' AS description,
           '/apps/fin?tab=budget' AS entry_path, 36 AS sort_order
    UNION ALL
    SELECT 'fl-fin-tax', '税务与发票',
           '税率税码、销项/进项发票池、发票查验、增值税汇总、附加税与企业所得税预缴、税款缴纳与税务台账',
           '/apps/fin?tab=tax', 37
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-fin-budget' AS app_id
    UNION ALL
    SELECT 'fl-fin-tax'
) a;
