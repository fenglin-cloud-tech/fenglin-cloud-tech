-- 薪酬与个税演示种子：6 类薪资项目、上海/深圳社保公积金比例、12 名员工薪资档案、
-- 6 条专项附加扣除样例，以及 tnt_demo 2026-12 算薪批次与工资表（DRAFT，可重新算薪）。
-- 档案与 HCM 演示租户员工（tnt_demo 10 人 + tnt_second 2 人）一一对应，便于跨租户隔离验证。

INSERT INTO pay_salary_item (id, tenant_id, code, name, item_type, category, taxable,
                             affects_social_base, default_amount, status, sort_order,
                             created_at, updated_at)
SELECT t.tenant_id || '_' || i.code, t.tenant_id, i.code, i.name, i.item_type, i.category,
       i.taxable, i.affects_social_base, i.default_amount, 'ACTIVE', i.sort_order,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'BASIC' AS code, '基本工资' AS name, 'EARNING' AS item_type, 'BASIC' AS category,
           TRUE AS taxable, TRUE AS affects_social_base, 0.00 AS default_amount, 10 AS sort_order
    UNION ALL SELECT 'ALLOWANCE', '岗位津贴', 'EARNING', 'ALLOWANCE', TRUE, TRUE, 1000.00, 20
    UNION ALL SELECT 'BONUS', '绩效奖金', 'EARNING', 'BONUS', TRUE, FALSE, 0.00, 30
    UNION ALL SELECT 'OVERTIME', '加班费', 'EARNING', 'OVERTIME', TRUE, FALSE, 0.00, 40
    UNION ALL SELECT 'ABSENCE', '缺勤扣款', 'DEDUCTION', 'ATTENDANCE', FALSE, TRUE, 0.00, 50
    UNION ALL SELECT 'OTHER_DEDUCTION', '其他扣款', 'DEDUCTION', 'OTHER', FALSE, FALSE, 0.00, 60
) i;

INSERT INTO pay_social_config (id, tenant_id, city, city_name, social_base_min, social_base_max,
                               pension_employee_rate, pension_employer_rate, medical_employee_rate,
                               medical_employer_rate, unemployment_employee_rate,
                               unemployment_employer_rate, injury_employer_rate,
                               maternity_employer_rate, housing_fund_base_min,
                               housing_fund_base_max, housing_fund_employee_rate,
                               housing_fund_employer_rate, effective_date, status, remark,
                               created_at, updated_at) VALUES
 ('psc_demo_shanghai', 'tnt_demo', 'SHANGHAI', '上海', 7384.00, 36921.00, 0.0800, 0.1600, 0.0200,
  0.0950, 0.0050, 0.0050, 0.0020, 0.0100, 2690.00, 36921.00, 0.0700, 0.0700,
  DATE '2026-07-01', 'ACTIVE', '2026 年度上海社保公积金比例', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('psc_demo_beijing', 'tnt_demo', 'BEIJING', '北京', 6821.00, 35283.00, 0.0800, 0.1600, 0.0200,
  0.0980, 0.0020, 0.0080, 0.0040, 0.0080, 2420.00, 35283.00, 0.1200, 0.1200,
  DATE '2026-07-01', 'ACTIVE', '2026 年度北京社保公积金比例', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('psc_second_shenzhen', 'tnt_second', 'SHENZHEN', '深圳', 4492.00, 26421.00, 0.0800, 0.1400, 0.0200,
  0.0700, 0.0030, 0.0070, 0.0020, 0.0050, 2360.00, 26421.00, 0.0500, 0.0500,
  DATE '2026-07-01', 'ACTIVE', '2026 年度深圳社保公积金比例', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO pay_salary_profile (id, tenant_id, employee_id, employee_no, employee_name, department_id,
                                department_name, legal_entity_id, base_salary, allowance_amount,
                                bonus_amount, other_deduction, social_city, social_base,
                                housing_fund_base, bank_name, bank_account_name, bank_account_no,
                                effective_date, status, remark, created_at, updated_at) VALUES
 ('psp_demo_001', 'tnt_demo', 'emp_demo_001', 'EMP-2024-001', '张三', 'dept_demo_rd', '研发中心',
  'le_demo', 28000.00, 2000.00, 3000.00, 0.00, 'SHANGHAI', NULL, NULL, '招商银行', '张三',
  '6214********0001', DATE '2026-01-01', 'ACTIVE', '研发中心高级后端工程师', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_002', 'tnt_demo', 'emp_demo_002', 'EMP-2022-001', '韩梅梅', 'dept_demo_hr', '人力资源部',
  'le_demo', 32000.00, 2500.00, 2000.00, 0.00, 'SHANGHAI', NULL, NULL, '工商银行', '韩梅梅',
  '6222********0002', DATE '2026-01-01', 'ACTIVE', '人力资源负责人', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_003', 'tnt_demo', 'emp_demo_003', 'EMP-2023-002', '王强', 'dept_demo_hr', '人力资源部',
  'le_demo', 24000.00, 2000.00, 1500.00, 0.00, 'SHANGHAI', NULL, NULL, '建设银行', '王强',
  '6217********0003', DATE '2026-01-01', 'ACTIVE', '人力资源业务伙伴', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_004', 'tnt_demo', 'emp_demo_004', 'EMP-2021-001', '李雷', 'dept_demo_rd', '研发中心',
  'le_demo', 45000.00, 4000.00, 5000.00, 0.00, 'SHANGHAI', 36921.00, 36921.00, '招商银行', '李雷',
  '6214********0004', DATE '2026-01-01', 'ACTIVE', '研发中心负责人，社保基数按上限封顶', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_005', 'tnt_demo', 'emp_demo_005', 'EMP-2026-001', '刘洋', 'dept_demo_rd', '研发中心',
  'le_demo', 16000.00, 1000.00, 0.00, 0.00, 'SHANGHAI', NULL, NULL, '中国银行', '刘洋',
  '6216********0005', DATE '2026-10-01', 'ACTIVE', '试用期员工', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_006', 'tnt_demo', 'emp_demo_006', 'EMP-2025-001', '赵敏', 'dept_demo_hr', '人力资源部',
  'le_demo', 21000.00, 1500.00, 1000.00, 0.00, 'SHANGHAI', NULL, NULL, '交通银行', '赵敏',
  '6222********0006', DATE '2026-01-01', 'ACTIVE', NULL, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_007', 'tnt_demo', 'emp_demo_007', 'EMP-2026-002', '陈晨', 'dept_demo_fin', '财务部',
  'le_demo', 18000.00, 1000.00, 0.00, 0.00, 'SHANGHAI', NULL, NULL, '浦发银行', '陈晨',
  '6225********0007', DATE '2026-11-02', 'ACTIVE', '试用期员工', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_008', 'tnt_demo', 'emp_demo_008', 'EMP-2020-001', '周敏', 'dept_demo_fin', '财务部',
  'le_demo', 36000.00, 3000.00, 2000.00, 0.00, 'SHANGHAI', NULL, NULL, '工商银行', '周敏',
  '6222********0008', DATE '2026-01-01', 'ACTIVE', '财务部负责人', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_009', 'tnt_demo', 'emp_demo_009', 'EMP-2024-002', '吴磊', 'dept_demo_rd', '研发中心',
  'le_demo', 26000.00, 2000.00, 1500.00, 0.00, 'SHANGHAI', NULL, NULL, '招商银行', '吴磊',
  '6214********0009', DATE '2026-01-01', 'ACTIVE', NULL, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_demo_010', 'tnt_demo', 'emp_demo_010', 'EMP-2026-003', '郑爽', 'dept_demo_hr', '人力资源部',
  'le_demo', 15000.00, 800.00, 0.00, 0.00, 'SHANGHAI', NULL, NULL, '建设银行', '郑爽',
  '6217********0010', DATE '2026-09-15', 'ACTIVE', '试用期员工', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_second_001', 'tnt_second', 'emp_second_001', 'MFG-2023-001', '李四', 'dept_second_hq', '制造基地',
  'le_second', 12000.00, 800.00, 500.00, 0.00, 'SHENZHEN', NULL, NULL, '中国银行', '李四',
  '6216********1001', DATE '2026-01-01', 'ACTIVE', '制造基地主任', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psp_second_002', 'tnt_second', 'emp_second_002', 'MFG-2026-001', '孙悦', 'dept_second_prod', '生产部',
  'le_second', 9000.00, 500.00, 0.00, 0.00, 'SHENZHEN', NULL, NULL, '农业银行', '孙悦',
  '6228********1002', DATE '2026-11-20', 'ACTIVE', '试用期生产操作员', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO pay_special_deduction (id, tenant_id, employee_id, employee_name, deduction_type,
                                   monthly_amount, start_month, end_month, status, remark,
                                   created_at, updated_at) VALUES
 ('psd_demo_001', 'tnt_demo', 'emp_demo_001', '张三', 'CHILDREN_EDUCATION', 2000.00, '2026-01',
  NULL, 'ACTIVE', '子女教育专项附加扣除', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psd_demo_002', 'tnt_demo', 'emp_demo_002', '韩梅梅', 'CHILDREN_EDUCATION', 2000.00, '2026-01',
  NULL, 'ACTIVE', '子女教育专项附加扣除', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psd_demo_003', 'tnt_demo', 'emp_demo_004', '李雷', 'HOUSING_LOAN', 1000.00, '2026-01',
  NULL, 'ACTIVE', '首套住房贷款利息扣除', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psd_demo_004', 'tnt_demo', 'emp_demo_008', '周敏', 'ELDERLY_CARE', 3000.00, '2026-01',
  NULL, 'ACTIVE', '赡养老人专项附加扣除', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psd_demo_005', 'tnt_demo', 'emp_demo_009', '吴磊', 'CONTINUING_EDUCATION', 400.00, '2026-09',
  NULL, 'ACTIVE', '继续教育专项附加扣除', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('psd_second_001', 'tnt_second', 'emp_second_001', '李四', 'CHILDREN_EDUCATION', 2000.00, '2026-01',
  NULL, 'ACTIVE', '子女教育专项附加扣除', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO pay_payroll_batch (id, tenant_id, batch_no, period_no, status, employee_count,
                               gross_total, social_employee_total, social_employer_total,
                               fund_employee_total, fund_employer_total, tax_total, net_total,
                               attendance_closed, calculated_at, submitted_at, approved_at,
                               approved_by, locked_at, remark, created_at, updated_at) VALUES
 ('pbt_demo_202612', 'tnt_demo', 'PAY-202612-001', '2026-12', 'DRAFT', 10,
  296800.00, 26556.71, 68794.51, 17704.47, 17704.47, 6211.88, 246326.94,
  FALSE, TIMESTAMP '2026-12-18 09:00:00', NULL, NULL, NULL, NULL, '2026 年 12 月种子算薪批次',
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO pay_payroll_item (id, tenant_id, batch_id, employee_id, employee_no, employee_name,
                              department_id, department_name, base_salary, allowance_amount,
                              bonus_amount, overtime_pay, attendance_deduction, other_deduction,
                              gross_amount, social_employee, social_employer, fund_employee,
                              fund_employer, special_deduction, taxable_income, tax_amount,
                              net_amount, absent_days, unpaid_leave_days, leave_days,
                              overtime_hours, cumulative_income, cumulative_tax, remark,
                              created_at) VALUES
 ('pit_demo_001', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_001', 'EMP-2024-001', '张三', 'dept_demo_rd', '研发中心',
  28000.00, 2000.00, 3000.00, 0.00, 0.00, 0.00, 33000.00,
  2940.00, 7616.00, 1960.00, 1960.00, 2000.00, 21100.00, 633.00, 27467.00,
  0.00, 0.00, 0.00, 0.00, 21100.00, 633.00, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_002', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_002', 'EMP-2022-001', '韩梅梅', 'dept_demo_hr', '人力资源部',
  32000.00, 2500.00, 2000.00, 0.00, 0.00, 0.00, 36500.00,
  3360.00, 8704.00, 2240.00, 2240.00, 2000.00, 23900.00, 717.00, 30183.00,
  0.00, 0.00, 0.00, 0.00, 23900.00, 717.00, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_003', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_003', 'EMP-2023-002', '王强', 'dept_demo_hr', '人力资源部',
  24000.00, 2000.00, 1500.00, 0.00, 0.00, 0.00, 27500.00,
  2520.00, 6528.00, 1680.00, 1680.00, 0.00, 18300.00, 549.00, 22751.00,
  0.00, 0.00, 0.00, 0.00, 18300.00, 549.00, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_004', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_004', 'EMP-2021-001', '李雷', 'dept_demo_rd', '研发中心',
  45000.00, 4000.00, 5000.00, 0.00, 0.00, 0.00, 54000.00,
  3876.71, 10042.51, 2584.47, 2584.47, 1000.00, 41538.82, 1633.88, 45904.94,
  0.00, 0.00, 0.00, 0.00, 41538.82, 1633.88, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_005', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_005', 'EMP-2026-001', '刘洋', 'dept_demo_rd', '研发中心',
  16000.00, 1000.00, 0.00, 0.00, 0.00, 0.00, 17000.00,
  1680.00, 4352.00, 1120.00, 1120.00, 0.00, 9200.00, 276.00, 13924.00,
  0.00, 0.00, 0.00, 0.00, 9200.00, 276.00, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_006', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_006', 'EMP-2025-001', '赵敏', 'dept_demo_hr', '人力资源部',
  21000.00, 1500.00, 1000.00, 0.00, 0.00, 0.00, 23500.00,
  2205.00, 5712.00, 1470.00, 1470.00, 0.00, 14825.00, 444.75, 19380.25,
  0.00, 0.00, 0.00, 0.00, 14825.00, 444.75, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_007', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_007', 'EMP-2026-002', '陈晨', 'dept_demo_fin', '财务部',
  18000.00, 1000.00, 0.00, 0.00, 0.00, 0.00, 19000.00,
  1890.00, 4896.00, 1260.00, 1260.00, 0.00, 10850.00, 325.50, 15524.50,
  0.00, 0.00, 0.00, 0.00, 10850.00, 325.50, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_008', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_008', 'EMP-2020-001', '周敏', 'dept_demo_fin', '财务部',
  36000.00, 3000.00, 2000.00, 0.00, 0.00, 0.00, 41000.00,
  3780.00, 9792.00, 2520.00, 2520.00, 3000.00, 26700.00, 801.00, 33899.00,
  0.00, 0.00, 0.00, 0.00, 26700.00, 801.00, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_009', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_009', 'EMP-2024-002', '吴磊', 'dept_demo_rd', '研发中心',
  26000.00, 2000.00, 1500.00, 0.00, 0.00, 0.00, 29500.00,
  2730.00, 7072.00, 1820.00, 1820.00, 400.00, 19550.00, 586.50, 24363.50,
  0.00, 0.00, 0.00, 0.00, 19550.00, 586.50, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00'),
 ('pit_demo_010', 'tnt_demo', 'pbt_demo_202612', 'emp_demo_010', 'EMP-2026-003', '郑爽', 'dept_demo_hr', '人力资源部',
  15000.00, 800.00, 0.00, 0.00, 0.00, 0.00, 15800.00,
  1575.00, 4080.00, 1050.00, 1050.00, 0.00, 8175.00, 245.25, 12929.75,
  0.00, 0.00, 0.00, 0.00, 8175.00, 245.25, '种子演示算薪，2026-12', TIMESTAMP '2026-12-18 09:00:00');

-- 种子批次同步写入个税明细，保证累计预扣在后续月份可继续累计。
INSERT INTO pay_tax_record (id, tenant_id, period_no, employee_id, employee_name, gross_amount,
                            social_employee, fund_employee, special_deduction, basic_deduction,
                            taxable_income, cumulative_income, cumulative_taxable, tax_rate,
                            quick_deduction, cumulative_tax, period_tax, created_at)
SELECT 'ptr_demo_' || i.employee_id, i.tenant_id, '2026-12', i.employee_id, i.employee_name,
       i.gross_amount, i.social_employee, i.fund_employee, i.special_deduction, 5000.00,
       i.taxable_income, i.cumulative_income, i.taxable_income,
       CASE WHEN i.taxable_income <= 36000 THEN 0.0300
            WHEN i.taxable_income <= 144000 THEN 0.1000
            ELSE 0.2000 END,
       CASE WHEN i.taxable_income <= 36000 THEN 0.00
            WHEN i.taxable_income <= 144000 THEN 2520.00
            ELSE 16920.00 END,
       i.tax_amount, i.tax_amount, TIMESTAMP '2026-12-18 09:00:00'
FROM pay_payroll_item i
WHERE i.tenant_id = 'tnt_demo' AND i.batch_id = 'pbt_demo_202612';
