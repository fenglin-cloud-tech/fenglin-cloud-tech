-- 全面预算与税务发票演示种子（演示租户 tnt_demo）：
--   1 个 2026 年度预算（部门/成本中心/项目/科目分解到 12 个期间）、执行数样例；
--   税率税码、销项/进项发票各 8 张、增值税汇总（销项-进项 + 附加税 + 企业所得税预缴）、
--   税款缴纳样例。历史样例不重复生成总账凭证，新建单据通过接口生成。

-- 税金及附加科目（税务计提场景）：6403 税金及附加，两个演示租户各一套。
INSERT INTO fin_account (id, tenant_id, code, name, parent_id, level_no, account_type,
                         balance_direction, auxiliary_dims, status, sort_order,
                         created_at, updated_at)
SELECT t.tenant_id || '_a_6403', t.tenant_id, '6403', '税金及附加', NULL, 1, 'EXPENSE',
       'DEBIT', NULL, 'ACTIVE', 241,
       TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

-- ---------------------------------------------------------------- 全面预算

INSERT INTO fin_budget (id, tenant_id, budget_no, name, fiscal_year, period_type, period_no,
                        version_no, status, currency, total_amount, description, created_by,
                        created_by_name, submitted_by, submitted_by_name, submitted_at,
                        approved_by, approved_by_name, approved_at, locked_by, locked_by_name,
                        locked_at, created_at, updated_at)
VALUES ('bud_demo_2026', 'tnt_demo', 'BG-2026-001', '2026 年度全面预算', 2026, 'ANNUAL', '2026',
        1, 'APPROVED', 'CNY', 0.0000,
        '年度预算按部门与科目分解到 12 个期间，含研发、财务与集团总部三个责任中心',
        'u_caiwu', '陈会计', 'u_caiwu', '陈会计', TIMESTAMP '2026-01-05 10:00:00',
        'u_caiwuzhuguan', '周主管', TIMESTAMP '2026-01-08 15:30:00',
        NULL, NULL, NULL, TIMESTAMP '2026-01-03 09:00:00', TIMESTAMP '2026-01-08 15:30:00');

INSERT INTO fin_budget_item (id, tenant_id, budget_id, line_no, account_id, account_code,
                             account_name, legal_entity, department, cost_center, project,
                             period_no, amount, created_at, updated_at)
SELECT 'bit_demo_' || c.combo_key || '_' || m.month_key, 'tnt_demo', 'bud_demo_2026',
       c.line_base + m.month_no, 'tnt_demo_a_' || c.account_code, c.account_code, c.account_name,
       'le_demo', c.department, c.cost_center, c.project, m.period_no, c.monthly_amount,
       TIMESTAMP '2026-01-03 09:00:00', TIMESTAMP '2026-01-03 09:00:00'
FROM (
    SELECT 'rd_office' AS combo_key, '660204' AS account_code, '办公费' AS account_name,
           'dept_demo_rd' AS department, 'CC-RD-001' AS cost_center,
           CAST(NULL AS VARCHAR(64)) AS project, 20000.0000 AS monthly_amount,
           0 AS line_base
    UNION ALL SELECT 'rd_travel', '660201', '差旅费', 'dept_demo_rd', 'CC-RD-001',
           'PRJ-2026-001', 15000.0000, 100
    UNION ALL SELECT 'fin_office', '660204', '办公费', 'dept_demo_fin', 'CC-FIN-001',
           NULL, 8000.0000, 200
    UNION ALL SELECT 'hq_meal', '660202', '业务招待费', 'dept_demo_hq', NULL,
           NULL, 12000.0000, 300
) c
CROSS JOIN (
    SELECT 1 AS month_no, '01' AS month_key, '2026-01' AS period_no
    UNION ALL SELECT 2, '02', '2026-02'
    UNION ALL SELECT 3, '03', '2026-03'
    UNION ALL SELECT 4, '04', '2026-04'
    UNION ALL SELECT 5, '05', '2026-05'
    UNION ALL SELECT 6, '06', '2026-06'
    UNION ALL SELECT 7, '07', '2026-07'
    UNION ALL SELECT 8, '08', '2026-08'
    UNION ALL SELECT 9, '09', '2026-09'
    UNION ALL SELECT 10, '10', '2026-10'
    UNION ALL SELECT 11, '11', '2026-11'
    UNION ALL SELECT 12, '12', '2026-12'
) m;

UPDATE fin_budget
SET total_amount = (SELECT COALESCE(SUM(amount), 0) FROM fin_budget_item
                    WHERE tenant_id = 'tnt_demo' AND budget_id = 'bud_demo_2026')
WHERE tenant_id = 'tnt_demo' AND id = 'bud_demo_2026';

INSERT INTO fin_budget_execution (id, tenant_id, budget_id, item_id, execution_type, period_no,
                                  amount, business_type, business_id, business_no, description,
                                  occurred_at, created_by, created_by_name, created_at)
VALUES ('bex_demo_0001', 'tnt_demo', 'bud_demo_2026', 'bit_demo_rd_travel_01', 'ACTUAL',
        '2026-01', 12000.0000, 'EXPENSE', 'exp_demo_001', 'EXP202612010001',
        '研发中心一月差旅报销实际', TIMESTAMP '2026-01-20 10:00:00', 'system', '历史数据导入',
        TIMESTAMP '2026-01-20 10:00:00'),
       ('bex_demo_0002', 'tnt_demo', 'bud_demo_2026', 'bit_demo_rd_travel_02', 'COMMITTED',
        '2026-02', 5000.0000, 'PURCHASE', 'po_demo_001', 'PO-2026-0001',
        '研发中心二月差旅预订占用', TIMESTAMP '2026-02-03 09:30:00', 'system', '历史数据导入',
        TIMESTAMP '2026-02-03 09:30:00'),
       ('bex_demo_0003', 'tnt_demo', 'bud_demo_2026', 'bit_demo_rd_office_01', 'ACTUAL',
        '2026-01', 15000.0000, 'EXPENSE', 'exp_demo_002', 'EXP202601150002',
        '研发中心一月办公用品实际', TIMESTAMP '2026-01-25 14:00:00', 'system', '历史数据导入',
        TIMESTAMP '2026-01-25 14:00:00'),
       ('bex_demo_0004', 'tnt_demo', 'bud_demo_2026', 'bit_demo_hq_meal_03', 'ACTUAL',
        '2026-03', 6000.0000, 'EXPENSE', 'exp_demo_003', 'EXP202603100003',
        '集团总部三月业务招待实际', TIMESTAMP '2026-03-18 11:00:00', 'system', '历史数据导入',
        TIMESTAMP '2026-03-18 11:00:00');

-- ---------------------------------------------------------------- 税率与税码

INSERT INTO fin_tax_rate (id, tenant_id, code, name, tax_type, rate, scope, status,
                          effective_from, remark, created_at, updated_at)
SELECT 'tax_rate_demo_' || r.code, 'tnt_demo', r.code, r.name, r.tax_type, r.rate, r.scope,
       'ACTIVE', DATE '2026-01-01', r.remark,
       TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'
FROM (
    SELECT 'VAT13' AS code, '增值税 13%' AS name, 'VAT' AS tax_type, 0.130000 AS rate,
           'BOTH' AS scope, '销售货物、加工修理修配劳务' AS remark
    UNION ALL SELECT 'VAT9', '增值税 9%', 'VAT', 0.090000, 'BOTH', '交通运输、建筑与不动产'
    UNION ALL SELECT 'VAT6', '增值税 6%', 'VAT', 0.060000, 'BOTH', '现代服务与信息技术服务'
    UNION ALL SELECT 'SURTAX', '附加税合计 12%', 'SURTAX', 0.120000, 'OUTPUT',
           '城建税 7% + 教育费附加 3% + 地方教育附加 2%'
    UNION ALL SELECT 'CIT25', '企业所得税 25%', 'CIT', 0.250000, 'OUTPUT', '企业所得税预缴率'
) r;

-- ---------------------------------------------------------------- 发票池（销项 8 张）

INSERT INTO fin_tax_invoice (id, tenant_id, direction, invoice_no, invoice_code, invoice_type,
                             invoice_date, period_no, partner_name, partner_tax_no, tax_code,
                             currency, amount_net, tax_rate, tax_amount, total_amount, status,
                             verification_status, verified_at, source, source_ref, remark,
                             created_by, created_by_name, created_at, updated_at)
SELECT 'tax_inv_out_' || i.seq, 'tnt_demo', 'OUTPUT', i.invoice_no, i.invoice_code,
       i.invoice_type, i.invoice_date, '2026-12', i.partner_name, i.partner_tax_no, i.tax_code,
       'CNY', i.amount_net, i.tax_rate, i.tax_amount, i.amount_net + i.tax_amount, 'REGISTERED',
       i.verification_status,
       CASE WHEN i.verification_status = 'VERIFIED' THEN TIMESTAMP '2026-12-21 09:00:00'
            ELSE NULL END,
       'MANUAL', NULL, i.remark, 'system', '历史数据导入',
       TIMESTAMP '2026-12-21 08:00:00', TIMESTAMP '2026-12-21 08:00:00'
FROM (
    SELECT '0001' AS seq, 'SX-202612-0001' AS invoice_no, '031002600111' AS invoice_code,
           'SPECIAL' AS invoice_type, DATE '2026-12-03' AS invoice_date,
           '星河科技（北京）有限公司' AS partner_name, '91110108MA01AR001A' AS partner_tax_no,
           'VAT13' AS tax_code, 100000.0000 AS amount_net, 0.130000 AS tax_rate,
           13000.0000 AS tax_amount, 'VERIFIED' AS verification_status,
           '年度平台服务费销项发票' AS remark
    UNION ALL SELECT '0002', 'SX-202612-0002', '031002600112', 'SPECIAL', DATE '2026-12-05',
           '云海智能制造股份有限公司', '91310115MA1K2B002B', 'VAT6', 50000.0000, 0.060000,
           3000.0000, 'PENDING', '智能制造中台服务费销项发票'
    UNION ALL SELECT '0003', 'SX-202612-0003', '031002600113', 'SPECIAL', DATE '2026-12-08',
           '恒信商贸（上海）有限公司', '91310104MA1G3C003C', 'VAT9', 80000.0000, 0.090000,
           7200.0000, 'PENDING', '运输服务销项发票'
    UNION ALL SELECT '0004', 'SX-202612-0004', '031002600114', 'GENERAL', DATE '2026-12-10',
           '蓝湾数字科技（深圳）有限公司', '91440300MA5D4D004D', 'VAT13', 30000.0000, 0.130000,
           3900.0000, 'PENDING', '数据治理服务销项发票'
    UNION ALL SELECT '0005', 'SX-202612-0005', '031002600115', 'SPECIAL', DATE '2026-12-12',
           '中科智联信息技术有限公司', '91110105MA01E5E005E', 'VAT13', 120000.0000, 0.130000,
           15600.0000, 'PENDING', '协同办公平台实施销项发票'
    UNION ALL SELECT '0006', 'SX-202612-0006', '031002600116', 'GENERAL', DATE '2026-12-15',
           '远东能源集团股份有限公司', '91310000MA1F6F006F', 'VAT6', 20000.0000, 0.060000,
           1200.0000, 'PENDING', '能源数据咨询服务销项发票'
    UNION ALL SELECT '0007', 'SX-202612-0007', '031002600117', 'SPECIAL', DATE '2026-12-18',
           '星河科技（北京）有限公司', '91110108MA01AR001A', 'VAT13', 60000.0000, 0.130000,
           7800.0000, 'PENDING', '运维支持服务销项发票'
    UNION ALL SELECT '0008', 'SX-202612-0008', '031002600118', 'SPECIAL', DATE '2026-12-20',
           '云海智能制造股份有限公司', '91310115MA1K2B002B', 'VAT9', 40000.0000, 0.090000,
           3600.0000, 'PENDING', '设备安装服务销项发票'
) i;

-- ---------------------------------------------------------------- 发票池（进项 8 张）

INSERT INTO fin_tax_invoice (id, tenant_id, direction, invoice_no, invoice_code, invoice_type,
                             invoice_date, period_no, partner_name, partner_tax_no, tax_code,
                             currency, amount_net, tax_rate, tax_amount, total_amount, status,
                             verification_status, verified_at, source, source_ref, remark,
                             created_by, created_by_name, created_at, updated_at)
SELECT 'tax_inv_in_' || i.seq, 'tnt_demo', 'INPUT', i.invoice_no, i.invoice_code,
       i.invoice_type, i.invoice_date, '2026-12', i.partner_name, i.partner_tax_no, i.tax_code,
       'CNY', i.amount_net, i.tax_rate, i.tax_amount, i.amount_net + i.tax_amount, 'REGISTERED',
       i.verification_status,
       CASE WHEN i.verification_status = 'VERIFIED' THEN TIMESTAMP '2026-12-21 09:30:00'
            ELSE NULL END,
       'MANUAL', NULL, i.remark, 'system', '历史数据导入',
       TIMESTAMP '2026-12-21 08:30:00', TIMESTAMP '2026-12-21 08:30:00'
FROM (
    SELECT '0001' AS seq, 'JX-202612-0001' AS invoice_no, '044002600221' AS invoice_code,
           'SPECIAL' AS invoice_type, DATE '2026-12-02' AS invoice_date,
           '华为云计算技术有限公司' AS partner_name, '91440300MA5G7G007G' AS partner_tax_no,
           'VAT13' AS tax_code, 40000.0000 AS amount_net, 0.130000 AS tax_rate,
           5200.0000 AS tax_amount, 'VERIFIED' AS verification_status,
           '云服务器年度采购进项发票' AS remark
    UNION ALL SELECT '0002', 'JX-202612-0002', '044002600222', 'SPECIAL', DATE '2026-12-04',
           '阿里云计算有限公司', '91330106MA2H8H008H', 'VAT13', 25000.0000, 0.130000,
           3250.0000, 'PENDING', '云数据库服务进项发票'
    UNION ALL SELECT '0003', 'JX-202612-0003', '044002600223', 'SPECIAL', DATE '2026-12-06',
           '京东企业购供应链有限公司', '91110302MA01J9J009J', 'VAT13', 15000.0000, 0.130000,
           1950.0000, 'PENDING', '办公设备采购进项发票'
    UNION ALL SELECT '0004', 'JX-202612-0004', '044002600224', 'GENERAL', DATE '2026-12-09',
           '上海聚力办公设备有限公司', '91310112MA1K0K010K', 'VAT13', 10000.0000, 0.130000,
           1300.0000, 'PENDING', '打印耗材进项发票'
    UNION ALL SELECT '0005', 'JX-202612-0005', '044002600225', 'GENERAL', DATE '2026-12-11',
           '神州差旅服务有限公司', '91110108MA01L1L011L', 'VAT6', 20000.0000, 0.060000,
           1200.0000, 'PENDING', '差旅服务结算进项发票'
    UNION ALL SELECT '0006', 'JX-202612-0006', '044002600226', 'SPECIAL', DATE '2026-12-14',
           '中软国际科技服务有限公司', '91110108MA01M2M012M', 'VAT13', 50000.0000, 0.130000,
           6500.0000, 'PENDING', '外包开发服务进度进项发票'
    UNION ALL SELECT '0007', 'JX-202612-0007', '044002600227', 'SPECIAL', DATE '2026-12-17',
           '华为云计算技术有限公司', '91440300MA5G7G007G', 'VAT13', 30000.0000, 0.130000,
           3900.0000, 'PENDING', '网络专线年度费用进项发票'
    UNION ALL SELECT '0008', 'JX-202612-0008', '044002600228', 'GENERAL', DATE '2026-12-19',
           '阿里云计算有限公司', '91330106MA2H8H008H', 'VAT13', 8000.0000, 0.130000,
           1040.0000, 'PENDING', '对象存储费用进项发票'
) i;

INSERT INTO fin_tax_verification (id, tenant_id, invoice_id, invoice_no, result, message,
                                  verified_by, verified_by_name, verified_at, created_at)
VALUES ('tax_ver_demo_0001', 'tnt_demo', 'tax_inv_out_0001', 'SX-202612-0001', 'PASS',
        '国家税务总局发票查验平台核验通过', 'u_caiwu', '陈会计',
        TIMESTAMP '2026-12-21 09:00:00', TIMESTAMP '2026-12-21 09:00:00'),
       ('tax_ver_demo_0002', 'tnt_demo', 'tax_inv_in_0001', 'JX-202612-0001', 'PASS',
        '国家税务总局发票查验平台核验通过', 'u_caiwu', '陈会计',
        TIMESTAMP '2026-12-21 09:30:00', TIMESTAMP '2026-12-21 09:30:00');

-- ---------------------------------------------------------------- 增值税汇总与缴款样例

INSERT INTO fin_tax_summary (id, tenant_id, period_no, output_tax, input_tax, vat_payable,
                             credit_carry_forward, surtax_rate, surtax_amount, cit_rate, cit_base,
                             cit_amount, total_payable, paid_amount, status, voucher_id,
                             voucher_no, remark, filed_by, filed_by_name, filed_at, created_at,
                             updated_at)
SELECT 'tax_sum_demo_202612', 'tnt_demo', '2026-12', o.tax_out, i.tax_in,
       o.tax_out - i.tax_in, 0.0000, 0.120000, ROUND((o.tax_out - i.tax_in) * 0.12, 4),
       0.250000, 200000.0000, 50000.0000,
       (o.tax_out - i.tax_in) + ROUND((o.tax_out - i.tax_in) * 0.12, 4) + 50000.0000,
       0.0000, 'CALCULATED', NULL, NULL, '2026-12 增值税、附加税与企业所得税预缴汇总样例',
       NULL, NULL, NULL,
       TIMESTAMP '2026-12-31 18:00:00', TIMESTAMP '2026-12-31 18:00:00'
FROM (SELECT COALESCE(SUM(tax_amount), 0) AS tax_out FROM fin_tax_invoice
      WHERE tenant_id = 'tnt_demo' AND direction = 'OUTPUT' AND period_no = '2026-12'
        AND status <> 'VOID') o
CROSS JOIN (SELECT COALESCE(SUM(tax_amount), 0) AS tax_in FROM fin_tax_invoice
            WHERE tenant_id = 'tnt_demo' AND direction = 'INPUT' AND period_no = '2026-12'
              AND status <> 'VOID') i;

INSERT INTO fin_tax_payment (id, tenant_id, payment_no, summary_id, period_no, tax_type, amount,
                             payment_date, method, reference_no, status, voucher_id, voucher_no,
                             remark, created_by, created_by_name, paid_by, paid_by_name, paid_at,
                             created_at, updated_at)
VALUES ('tax_pay_demo_0001', 'tnt_demo', 'TAX-202612-0001', 'tax_sum_demo_202612', '2026-12',
-- 演示缴款单日期落在演示账套启用的 2026-12 期间内；确认缴款时按该日期生成凭证期间
        'VAT', 30960.0000, DATE '2026-12-31', 'BANK', 'TRF-TAX-20261231-001', 'DRAFT', NULL, NULL,
        '2026-12 增值税缴款草稿', 'u_caiwu', '陈会计', NULL, NULL, NULL,
        TIMESTAMP '2026-12-31 18:10:00', TIMESTAMP '2026-12-31 18:10:00');
