-- 客户域 P2 批次二两个单元上线：售后服务与工单、渠道与经销。
-- 归属丰麟云客户微应用，前端按 tab 切换：/apps/crm?tab=service|channel。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云客户', 'CRM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-19 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-crm-service' AS app_id, '售后服务与工单' AS name,
           '服务请求受理、派单与工程师、SLA 计时与升级、备件领用引用 SCM 库存、服务记录与回访、满意度、服务合同与保养计划' AS description,
           '/apps/crm?tab=service' AS entry_path, 55 AS sort_order
    UNION ALL
    SELECT 'fl-crm-channel', '渠道与经销',
           '经销商准入与等级、渠道政策与价格、返利规则与结算、渠道订单、渠道库存上报与渠道门户数据视图',
           '/apps/crm?tab=channel', 56
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-19 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-crm-service' AS app_id
    UNION ALL
    SELECT 'fl-crm-channel'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
