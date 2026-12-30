-- 客户域 P1 扩展两单元上线：订单与履约、会员与营销。
-- 归属丰麟云客户微应用，前端按 tab 切换：/apps/crm?tab=order|member。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云客户', 'CRM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-crm-order' AS app_id, '订单与履约' AS name,
           '销售订单由报价/合同转入或手工录入，订单行、确认、库存分配、发货签收、退货、回款与发票关联' AS description,
           '/apps/crm?tab=order' AS entry_path, 53 AS sort_order
    UNION ALL
    SELECT 'fl-crm-member', '会员与营销',
           '会员档案与等级、积分台账、优惠券、客群分群、营销活动、活动成员、ROI 指标与营销事件',
           '/apps/crm?tab=member', 54
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-crm-order' AS app_id
    UNION ALL
    SELECT 'fl-crm-member'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
