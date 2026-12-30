-- 智能应用域四单元上线：智能预测、风险预警、智能审单、智能问答。
-- 统一入口 /apps/ai，前端按 tab 切换：/apps/ai?tab=forecast|risk|audit|assistant。
-- 域服务 fl-biz-ai（8099），表前缀 ai_*，报表与指标资产仍归数据域（fl-bi）。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云数据', 'AI', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 12:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-ai' AS app_id, '智能预测' AS name,
           '销售与现金流预测：客户/物料/区域/期间维度，移动平均/指数平滑/线性回归，置信区间与回测准确率'
           AS description, '/apps/ai?tab=forecast' AS entry_path, 93 AS sort_order
    UNION ALL SELECT 'fl-ai-risk', '风险预警',
           '客户流失评分分层与特征贡献、收入/成本/库存/回款序列离群点检测与预警确认',
           '/apps/ai?tab=risk', 94
    UNION ALL SELECT 'fl-ai-audit', '智能审单',
           '报销、发票、合同规则引擎与模型建议：合规风险分、重复票据、超标准、异常供应商，仅建议不过账',
           '/apps/ai?tab=audit', 95
    UNION ALL SELECT 'fl-ai-assistant', '智能问答',
           '基于租户内指标与业务数据的受限问答，答案带数据来源与口径引用，不编造',
           '/apps/ai?tab=assistant', 96
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 12:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-ai' AS app_id
    UNION ALL SELECT 'fl-ai-risk'
    UNION ALL SELECT 'fl-ai-audit'
    UNION ALL SELECT 'fl-ai-assistant'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
