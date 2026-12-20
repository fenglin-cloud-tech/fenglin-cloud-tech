-- 协同办公「档案与知识」单元上线：应用中心新增「档案管理」与「知识库」两个入口，
-- 均归属丰麟云协同微应用，前端按 tab 切换：/apps/oac?tab=archive|knowledge。
-- 原「协同办公」应用 fl-oa 保持 /apps/oac 不变。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云协同', 'OAC', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-oac-archive' AS app_id, '档案管理' AS name,
           '档案分类、案卷与文件元数据、保管期限与到期提醒、借阅审批与归还、版本与访问日志' AS description,
           '/apps/oac?tab=archive' AS entry_path, 93 AS sort_order
    UNION ALL
    SELECT 'fl-oac-knowledge', '知识库',
           '知识空间、分类、文章版本、评论、审核发布、全文检索与公开/部门/私有权限',
           '/apps/oac?tab=knowledge', 94
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-oac-archive' AS app_id
    UNION ALL
    SELECT 'fl-oac-knowledge'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
