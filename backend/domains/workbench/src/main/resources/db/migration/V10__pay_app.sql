-- 薪酬与个税上线：在工作台应用中心新增「薪酬与个税」，入口指向 /apps/pay。
-- 与费用/财务等应用一致，两个演示租户默认订阅，便于统一工作台单点进入。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, 'fl-pay', '薪酬与个税', '丰麟云人力', 'PAY',
       '薪资档案、月度算薪、个税预扣与工资条发放', 'READY', '/apps/pay', 25,
       TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, 'fl-pay', 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-01 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;
