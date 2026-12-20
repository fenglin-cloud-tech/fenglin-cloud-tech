-- 财务会计演示种子：演示科目表、2026 年 12 个会计期间、期初余额、核算维度、
-- 币种与汇率、费用类别到科目的映射。演示租户 tnt_demo 与隔离验证租户 tnt_second 各一套。

INSERT INTO fin_currency (id, tenant_id, code, name, symbol, decimal_places, base_currency,
                          status, created_at, updated_at)
SELECT t.tenant_id || '_cur_' || c.code, t.tenant_id, c.code, c.name, c.symbol,
       c.decimal_places, c.base_currency, 'ACTIVE',
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'CNY' AS code, '人民币' AS name, '¥' AS symbol, 2 AS decimal_places, TRUE AS base_currency
    UNION ALL SELECT 'USD', '美元', '$', 2, FALSE
    UNION ALL SELECT 'EUR', '欧元', '€', 2, FALSE
) c;

INSERT INTO fin_exchange_rate (id, tenant_id, from_currency, to_currency, rate_date, rate,
                               created_at, updated_at)
SELECT t.tenant_id || '_fx_' || r.from_currency, t.tenant_id, r.from_currency, 'CNY',
       DATE '2026-12-01', r.rate, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'USD' AS from_currency, 7.10000000 AS rate
    UNION ALL SELECT 'EUR', 7.75000000
) r;

INSERT INTO fin_account (id, tenant_id, code, name, parent_id, level_no, account_type,
                         balance_direction, auxiliary_dims, status, sort_order,
                         created_at, updated_at)
SELECT t.tenant_id || '_a_' || a.code, t.tenant_id, a.code, a.name,
       CASE WHEN a.parent_code IS NULL THEN NULL
            ELSE t.tenant_id || '_a_' || a.parent_code END,
       CASE WHEN a.parent_code IS NULL THEN 1 ELSE 2 END,
       a.account_type, a.balance_direction, a.auxiliary_dims, 'ACTIVE', a.sort_order,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT '1001' AS code, '库存现金' AS name, CAST(NULL AS VARCHAR(16)) AS parent_code,
           'ASSET' AS account_type, 'DEBIT' AS balance_direction,
           CAST(NULL AS VARCHAR(200)) AS auxiliary_dims, 10 AS sort_order
    UNION ALL SELECT '1002', '银行存款', NULL, 'ASSET', 'DEBIT', NULL, 20
    UNION ALL SELECT '1012', '其他货币资金', NULL, 'ASSET', 'DEBIT', NULL, 30
    UNION ALL SELECT '1122', '应收账款', NULL, 'ASSET', 'DEBIT', 'LEGAL_ENTITY', 40
    UNION ALL SELECT '1221', '其他应收款', NULL, 'ASSET', 'DEBIT', NULL, 50
    UNION ALL SELECT '1403', '原材料', NULL, 'ASSET', 'DEBIT', NULL, 60
    UNION ALL SELECT '1601', '固定资产', NULL, 'ASSET', 'DEBIT', NULL, 70
    UNION ALL SELECT '1602', '累计折旧', NULL, 'ASSET', 'CREDIT', NULL, 80
    UNION ALL SELECT '2202', '应付账款', NULL, 'LIABILITY', 'CREDIT', 'LEGAL_ENTITY', 90
    UNION ALL SELECT '2211', '应付职工薪酬', NULL, 'LIABILITY', 'CREDIT', NULL, 100
    UNION ALL SELECT '2221', '应交税费', NULL, 'LIABILITY', 'CREDIT', NULL, 110
    UNION ALL SELECT '2241', '其他应付款', NULL, 'LIABILITY', 'CREDIT', NULL, 120
    UNION ALL SELECT '224101', '员工报销款', '2241', 'LIABILITY', 'CREDIT', NULL, 130
    UNION ALL SELECT '4001', '实收资本', NULL, 'EQUITY', 'CREDIT', NULL, 140
    UNION ALL SELECT '4103', '本年利润', NULL, 'EQUITY', 'CREDIT', NULL, 150
    UNION ALL SELECT '4104', '利润分配', NULL, 'EQUITY', 'CREDIT', NULL, 160
    UNION ALL SELECT '5001', '生产成本', NULL, 'COST', 'DEBIT', 'COST_CENTER', 170
    UNION ALL SELECT '6001', '主营业务收入', NULL, 'REVENUE', 'CREDIT', NULL, 180
    UNION ALL SELECT '6051', '其他业务收入', NULL, 'REVENUE', 'CREDIT', NULL, 190
    UNION ALL SELECT '6401', '主营业务成本', NULL, 'EXPENSE', 'DEBIT', NULL, 200
    UNION ALL SELECT '6601', '销售费用', NULL, 'EXPENSE', 'DEBIT', NULL, 210
    UNION ALL SELECT '660101', '差旅费', '6601', 'EXPENSE', 'DEBIT', NULL, 211
    UNION ALL SELECT '660102', '业务招待费', '6601', 'EXPENSE', 'DEBIT', NULL, 212
    UNION ALL SELECT '660103', '会议费', '6601', 'EXPENSE', 'DEBIT', NULL, 213
    UNION ALL SELECT '6602', '管理费用', NULL, 'EXPENSE', 'DEBIT', NULL, 220
    UNION ALL SELECT '660201', '差旅费', '6602', 'EXPENSE', 'DEBIT', NULL, 221
    UNION ALL SELECT '660202', '业务招待费', '6602', 'EXPENSE', 'DEBIT', NULL, 222
    UNION ALL SELECT '660203', '会议费', '6602', 'EXPENSE', 'DEBIT', NULL, 223
    UNION ALL SELECT '660204', '办公费', '6602', 'EXPENSE', 'DEBIT', NULL, 224
    UNION ALL SELECT '660205', '办公设备费', '6602', 'EXPENSE', 'DEBIT', NULL, 225
    UNION ALL SELECT '660206', '折旧费', '6602', 'EXPENSE', 'DEBIT', NULL, 226
    UNION ALL SELECT '660207', '职工薪酬', '6602', 'EXPENSE', 'DEBIT', NULL, 227
    UNION ALL SELECT '6603', '财务费用', NULL, 'EXPENSE', 'DEBIT', NULL, 230
    UNION ALL SELECT '6801', '所得税费用', NULL, 'EXPENSE', 'DEBIT', NULL, 240
) a;

INSERT INTO fin_period (id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                        status, closed_at, closed_by, created_at, updated_at)
SELECT t.tenant_id || '_p_' || p.period_no, t.tenant_id, 2026, p.month_no, p.period_no,
       p.start_date, p.end_date, 'OPEN', NULL, NULL,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 1 AS month_no, '2026-01' AS period_no, DATE '2026-01-01' AS start_date,
           DATE '2026-01-31' AS end_date
    UNION ALL SELECT 2, '2026-02', DATE '2026-02-01', DATE '2026-02-28'
    UNION ALL SELECT 3, '2026-03', DATE '2026-03-01', DATE '2026-03-31'
    UNION ALL SELECT 4, '2026-04', DATE '2026-04-01', DATE '2026-04-30'
    UNION ALL SELECT 5, '2026-05', DATE '2026-05-01', DATE '2026-05-31'
    UNION ALL SELECT 6, '2026-06', DATE '2026-06-01', DATE '2026-06-30'
    UNION ALL SELECT 7, '2026-07', DATE '2026-07-01', DATE '2026-07-31'
    UNION ALL SELECT 8, '2026-08', DATE '2026-08-01', DATE '2026-08-31'
    UNION ALL SELECT 9, '2026-09', DATE '2026-09-01', DATE '2026-09-30'
    UNION ALL SELECT 10, '2026-10', DATE '2026-10-01', DATE '2026-10-31'
    UNION ALL SELECT 11, '2026-11', DATE '2026-11-01', DATE '2026-11-30'
    UNION ALL SELECT 12, '2026-12', DATE '2026-12-01', DATE '2026-12-31'
) p;

INSERT INTO fin_dimension (id, tenant_id, dim_type, code, name, status, created_at, updated_at)
SELECT t.tenant_id || '_dim_' || d.dim_type || '_' || d.code, t.tenant_id, d.dim_type, d.code,
       d.name, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'LEGAL_ENTITY' AS dim_type, 'le_demo' AS code, '丰麟云创科技有限公司' AS name
    UNION ALL SELECT 'DEPARTMENT', 'dept_demo_hq', '集团总部'
    UNION ALL SELECT 'DEPARTMENT', 'dept_demo_rd', '研发中心'
    UNION ALL SELECT 'DEPARTMENT', 'dept_demo_hr', '人力资源部'
    UNION ALL SELECT 'DEPARTMENT', 'dept_demo_fin', '财务部'
    UNION ALL SELECT 'COST_CENTER', 'CC-RD-001', '研发中心成本中心'
    UNION ALL SELECT 'COST_CENTER', 'CC-FIN-001', '财务共享成本中心'
    UNION ALL SELECT 'PROJECT', 'PRJ-2026-001', '丰麟云枢 P0 实施项目'
) d;

INSERT INTO fin_opening_balance (id, tenant_id, fiscal_year, account_id, debit_amount,
                                 credit_amount, created_at, updated_at)
SELECT t.tenant_id || '_ob_2026_' || b.code, t.tenant_id, 2026,
       t.tenant_id || '_a_' || b.code, b.debit_amount, b.credit_amount,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT '1002' AS code, 5000000.0000 AS debit_amount, 0.0000 AS credit_amount
    UNION ALL SELECT '1122', 1200000.0000, 0.0000
    UNION ALL SELECT '1403', 800000.0000, 0.0000
    UNION ALL SELECT '1601', 3000000.0000, 0.0000
    UNION ALL SELECT '1602', 0.0000, 600000.0000
    UNION ALL SELECT '2202', 0.0000, 900000.0000
    UNION ALL SELECT '2211', 0.0000, 400000.0000
    UNION ALL SELECT '2221', 0.0000, 200000.0000
    UNION ALL SELECT '224101', 0.0000, 300000.0000
    UNION ALL SELECT '4001', 0.0000, 7000000.0000
    UNION ALL SELECT '4104', 0.0000, 600000.0000
) b;

-- 费用类别到科目的映射：借方费用科目，贷方其他应付款—员工报销款。
INSERT INTO fin_expense_category_account (tenant_id, category, expense_account_id,
                                          payable_account_id, created_at, updated_at)
SELECT t.tenant_id, m.category, t.tenant_id || '_a_' || m.expense_code,
       t.tenant_id || '_a_224101', TIMESTAMP '2026-12-01 00:00:00',
       TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'TRAVEL' AS category, '660201' AS expense_code
    UNION ALL SELECT 'MEAL', '660202'
    UNION ALL SELECT 'MEETING', '660203'
    UNION ALL SELECT 'EQUIPMENT', '660205'
    UNION ALL SELECT 'OTHER', '660204'
) m;
