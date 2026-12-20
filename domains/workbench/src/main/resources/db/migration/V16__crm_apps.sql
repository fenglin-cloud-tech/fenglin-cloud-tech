-- 客户三单元上线：客户 360、线索与商机、报价与销售合同。
-- 原「丰麟云客户」占位改为三个统一入口，均归属丰麟云客户微应用，
-- 前端按 tab 切换：/apps/crm?tab=account|lead|quote。应用标识 fl-crm 保持不变。

UPDATE wb_app
SET name = '丰麟云客户', description = '客户主数据与 360、线索与商机、报价与销售合同全流程管理',
    availability = 'READY', entry_path = '/apps/crm?tab=account'
WHERE app_id = 'fl-crm';

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云客户', 'CRM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-crm-account' AS app_id, '客户 360' AS name,
           '客户主数据、联系人、活动时间线，聚合商机/报价/合同与应收发票、订单只读快照' AS description,
           '/apps/crm?tab=account' AS entry_path, 50 AS sort_order
    UNION ALL
    SELECT 'fl-crm-lead', '线索与商机',
           '线索来源与转化、商机阶段推进、金额与赢率预测、赢输原因与竞争对手',
           '/apps/crm?tab=lead', 51
    UNION ALL
    SELECT 'fl-crm-quote', '报价与销售合同',
           '多版本报价、行项目、折扣审批、转销售合同，合同条款、分期与签署履约',
           '/apps/crm?tab=quote', 52
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-crm' AS app_id
    UNION ALL
    SELECT 'fl-crm-account'
    UNION ALL
    SELECT 'fl-crm-lead'
    UNION ALL
    SELECT 'fl-crm-quote'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
