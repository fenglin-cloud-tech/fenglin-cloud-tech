-- 商旅与差旅、资金与银企、集团合并应用上线：在「丰麟云财务」品牌下新增三个统一入口，
-- 前端按 tab 切换：/apps/fin?tab=travel、/apps/fin?tab=treasury、
-- /apps/fin?tab=consolidation。其他应用保持不变。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云财务', 'FIN', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-fin-travel' AS app_id, '商旅与差旅' AS name,
           '出差申请与审批、职级/城市/淡旺季差旅标准、机票酒店用车协议价预订、改签取消、月度对账与报销回写' AS description,
           '/apps/fin?tab=travel' AS entry_path, 38 AS sort_order
    UNION ALL
    SELECT 'fl-fin-treasury', '资金与银企',
           '银行账户、周/月资金计划、收付款指令、银企直联、资金归集、头寸余额与票据管理',
           '/apps/fin?tab=treasury', 39
    UNION ALL
    SELECT 'fl-fin-consolidation', '集团合并',
           '合并架构与持股比例、内部交易与往来对账、抵消分录与权益抵消、合并三大报表与多口径披露',
           '/apps/fin?tab=consolidation', 40
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-fin-travel' AS app_id
    UNION ALL
    SELECT 'fl-fin-treasury'
    UNION ALL
    SELECT 'fl-fin-consolidation'
) a;
