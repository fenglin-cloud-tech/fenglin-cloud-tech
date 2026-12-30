-- 合同域批次一两个单元上线：应用中心新增「法务与诉讼」「内控与审计」入口，
-- 均归属丰麟云合同品牌，前端按 tab 切换：/apps/grc?tab=legal|audit。
-- 域服务 fl-biz-grc（8091），表前缀 grc_legal_* / grc_audit_*，
-- 权限点 grc:legal:read/write/close、grc:audit:read/write/execute。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云合同', 'GRC', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-grc-legal' AS app_id, '法务与诉讼' AS name,
           '案件登记与立案/审理/判决/执行/关闭、外聘律所与律师、法律咨询工单、商标专利软著台账、法律风险台账、案件费用与回款' AS description,
           '/apps/grc?tab=legal' AS entry_path, 100 AS sort_order
    UNION ALL
    SELECT 'fl-grc-audit', '内控与审计',
           '风险矩阵、内控流程与关键控制点、审计计划与项目、审计底稿、问题与整改跟踪、匿名举报与调查',
           '/apps/grc?tab=audit', 101
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-grc-legal' AS app_id
    UNION ALL
    SELECT 'fl-grc-audit'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
