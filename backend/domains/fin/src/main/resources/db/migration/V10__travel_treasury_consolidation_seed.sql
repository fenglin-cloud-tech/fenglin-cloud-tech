-- 商旅与差旅、资金与银企、集团合并演示种子（演示租户 tnt_demo）。
-- 覆盖：差旅标准、出差申请、协议价库与预订、银行账户、周/月资金计划、付款指令、
-- 资金归集池、票据，集团主体与持股比例、主体报表数、内部交易与已完成合并批次（含抵消分录）。

-- ---------------------------------------------------------------- 商旅与差旅

INSERT INTO fin_travel_standard (id, tenant_id, grade, city_tier, season, hotel_limit,
                                 meal_allowance, transport_class, local_transport_limit,
                                 effective_from, status, created_at, updated_at)
VALUES ('ts_demo_p6_t1_normal', 'tnt_demo', 'P6', 'T1', 'NORMAL', 600.0000, 120.0000,
        'ECONOMY', 100.0000, DATE '2026-01-01', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ts_demo_p6_t1_peak', 'tnt_demo', 'P6', 'T1', 'PEAK', 800.0000, 120.0000,
        'ECONOMY', 100.0000, DATE '2026-01-01', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ts_demo_p7_t1_normal', 'tnt_demo', 'P7', 'T1', 'NORMAL', 800.0000, 150.0000,
        'BUSINESS', 150.0000, DATE '2026-01-01', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ts_demo_p6_t2_normal', 'tnt_demo', 'P6', 'T2', 'NORMAL', 450.0000, 100.0000,
        'ECONOMY', 80.0000, DATE '2026-01-01', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ts_demo_m3_t1_normal', 'tnt_demo', 'M3', 'T1', 'NORMAL', 1200.0000, 200.0000,
        'FIRST', 200.0000, DATE '2026-01-01', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO fin_travel_request (id, tenant_id, request_no, applicant_id, applicant_name,
                                department, cost_center, destination_city, city_tier, start_date,
                                end_date, days, purpose, grade, status, estimated_amount,
                                currency, reject_reason, submitted_at, approved_by,
                                approved_by_name, approved_at, cancelled_at, created_at,
                                updated_at)
VALUES ('tr_demo_0001', 'tnt_demo', 'TR-202612-0001', 'u_caiwu', '陈会计', 'dept_demo_fin',
        'CC-FIN-001', '北京', 'T1', DATE '2026-12-08', DATE '2026-12-10', 3,
        '集团年度财务决算现场沟通', 'P6', 'APPROVED', 6800.0000, 'CNY', NULL,
        TIMESTAMP '2026-12-01 09:20:00', 'u_caiwuzhuguan', '周主管',
        TIMESTAMP '2026-12-01 14:10:00', NULL, TIMESTAMP '2026-12-01 09:00:00',
        TIMESTAMP '2026-12-01 14:10:00'),
       ('tr_demo_0002', 'tnt_demo', 'TR-202612-0002', 'u_caiwu', '陈会计', 'dept_demo_fin',
        'CC-FIN-001', '上海', 'T1', DATE '2026-12-18', DATE '2026-12-19', 2,
        '银行授信材料补充', 'P6', 'SUBMITTED', 3200.0000, 'CNY', NULL,
        TIMESTAMP '2026-12-14 10:05:00', NULL, NULL, NULL, NULL,
        TIMESTAMP '2026-12-14 09:40:00', TIMESTAMP '2026-12-14 10:05:00');

INSERT INTO fin_travel_agreement (id, tenant_id, supplier_code, supplier_name, product_type,
                                  city, grade, agreement_price, currency, valid_from, valid_to,
                                  status, created_at, updated_at)
VALUES ('ta_demo_air_bj', 'tnt_demo', 'SUP-AIR-01', '中国国际航空股份有限公司', 'FLIGHT',
        '北京', 'P6', 1200.0000, 'CNY', DATE '2026-01-01', DATE '2026-12-31', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ta_demo_air_sh', 'tnt_demo', 'SUP-AIR-01', '中国国际航空股份有限公司', 'FLIGHT',
        '上海', 'P6', 980.0000, 'CNY', DATE '2026-01-01', DATE '2026-12-31', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ta_demo_hotel_bj', 'tnt_demo', 'SUP-HTL-01', '华住会酒店管理有限公司', 'HOTEL',
        '北京', 'P6', 600.0000, 'CNY', DATE '2026-01-01', DATE '2026-12-31', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ta_demo_hotel_sh', 'tnt_demo', 'SUP-HTL-01', '华住会酒店管理有限公司', 'HOTEL',
        '上海', 'P6', 520.0000, 'CNY', DATE '2026-01-01', DATE '2026-12-31', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
       ('ta_demo_car_bj', 'tnt_demo', 'SUP-CAR-01', '神州租车有限公司', 'CAR',
        '北京', 'P6', 350.0000, 'CNY', DATE '2026-01-01', DATE '2026-12-31', 'ACTIVE',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO fin_travel_booking (id, tenant_id, booking_no, request_id, request_no,
                                booking_type, supplier_code, supplier_name, agreement_price,
                                unit_price, quantity, amount, currency, status, external_ref,
                                booked_at, changed_at, cancelled_at, cancel_reason, change_count,
                                created_at, updated_at)
VALUES ('tb_demo_0001', 'tnt_demo', 'TRB-202612-0001', 'tr_demo_0001', 'TR-202612-0001',
        'FLIGHT', 'SUP-AIR-01', '中国国际航空股份有限公司', TRUE, 1200.0000, 1.00, 1200.0000,
        'CNY', 'BOOKED', 'MOCK-AIR-20261202-0001', TIMESTAMP '2026-12-02 10:00:00', NULL, NULL,
        NULL, 0, TIMESTAMP '2026-12-02 10:00:00', TIMESTAMP '2026-12-02 10:00:00'),
       ('tb_demo_0002', 'tnt_demo', 'TRB-202612-0002', 'tr_demo_0001', 'TR-202612-0001',
        'HOTEL', 'SUP-HTL-01', '华住会酒店管理有限公司', TRUE, 600.0000, 2.00, 1200.0000,
        'CNY', 'BOOKED', 'MOCK-HTL-20261202-0001', TIMESTAMP '2026-12-02 10:05:00', NULL, NULL,
        NULL, 0, TIMESTAMP '2026-12-02 10:05:00', TIMESTAMP '2026-12-02 10:05:00'),
       ('tb_demo_0003', 'tnt_demo', 'TRB-202612-0003', 'tr_demo_0001', 'TR-202612-0001',
        'CAR', 'SUP-CAR-01', '神州租车有限公司', TRUE, 350.0000, 3.00, 1050.0000,
        'CNY', 'BOOKED', 'MOCK-CAR-20261202-0001', TIMESTAMP '2026-12-02 10:10:00', NULL, NULL,
        NULL, 0, TIMESTAMP '2026-12-02 10:10:00', TIMESTAMP '2026-12-02 10:10:00');

-- ---------------------------------------------------------------- 资金与银企

INSERT INTO fin_bank_account (id, tenant_id, account_no, account_name, bank_name, bank_code,
                              account_type, currency, entity_code, opening_balance,
                              current_balance, status, created_at, updated_at)
VALUES ('ba_demo_001', 'tnt_demo', '6222020000000001', '丰麟云创科技有限公司基本户',
        '中国工商银行北京中关村支行', 'ICBC', 'BASIC', 'CNY', 'le_demo', 5000000.0000,
        5620000.0000, 'ACTIVE', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
       ('ba_demo_002', 'tnt_demo', '6222020000000002', '丰麟云创科技有限公司一般户',
        '中国建设银行北京海淀支行', 'CCB', 'GENERAL', 'CNY', 'le_demo', 2000000.0000,
        1980000.0000, 'ACTIVE', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
       ('ba_demo_003', 'tnt_demo', '6222020000000003', '丰麟云创研发中心专户',
        '招商银行北京分行', 'CMB', 'SPECIAL', 'CNY', 'le_demo', 800000.0000,
        850000.0000, 'ACTIVE', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00');

INSERT INTO fin_fund_plan (id, tenant_id, plan_no, name, period_type, period_no, entity_code,
                           currency, status, inflow_total, outflow_total, net_amount,
                           description, created_by, created_by_name, submitted_at, approved_by,
                           approved_by_name, approved_at, created_at, updated_at)
VALUES ('fp_demo_w51', 'tnt_demo', 'FP-2026-W51', '2026 年第 51 周资金计划', 'WEEKLY',
        '2026-W51', 'le_demo', 'CNY', 'APPROVED', 1200000.0000, 900000.0000, 300000.0000,
        '年末回款集中周，安排供应商付款与工资备付', 'u_caiwu', '陈会计',
        TIMESTAMP '2026-12-14 09:00:00', 'u_caiwuzhuguan', '周主管',
        TIMESTAMP '2026-12-14 15:00:00', TIMESTAMP '2026-12-14 08:30:00',
        TIMESTAMP '2026-12-14 15:00:00'),
       ('fp_demo_m12', 'tnt_demo', 'FP-2026-12', '2026 年 12 月资金计划', 'MONTHLY',
        '2026-12', 'le_demo', 'CNY', 'DRAFT', 5000000.0000, 4200000.0000, 800000.0000,
        '月度滚动资金计划（编制中）', 'u_caiwu', '陈会计', NULL, NULL, NULL, NULL,
        TIMESTAMP '2026-12-05 10:00:00', TIMESTAMP '2026-12-05 10:00:00');

INSERT INTO fin_fund_plan_item (id, tenant_id, plan_id, line_no, direction, category,
                                expected_date, amount, account_id, description, created_at)
VALUES ('fpi_demo_w51_1', 'tnt_demo', 'fp_demo_w51', 1, 'INFLOW', 'SALES_COLLECTION',
        DATE '2026-12-15', 900000.0000, 'ba_demo_001', '星河科技年度服务费回款',
        TIMESTAMP '2026-12-14 08:30:00'),
       ('fpi_demo_w51_2', 'tnt_demo', 'fp_demo_w51', 2, 'INFLOW', 'OTHER', DATE '2026-12-18',
        300000.0000, 'ba_demo_002', '票据贴现回款', TIMESTAMP '2026-12-14 08:30:00'),
       ('fpi_demo_w51_3', 'tnt_demo', 'fp_demo_w51', 3, 'OUTFLOW', 'SUPPLIER_PAYMENT',
        DATE '2026-12-16', 700000.0000, 'ba_demo_001', '云资源与外包服务付款',
        TIMESTAMP '2026-12-14 08:30:00'),
       ('fpi_demo_w51_4', 'tnt_demo', 'fp_demo_w51', 4, 'OUTFLOW', 'PAYROLL',
        DATE '2026-12-17', 200000.0000, 'ba_demo_001', '12 月工资备付',
        TIMESTAMP '2026-12-14 08:30:00'),
       ('fpi_demo_m12_1', 'tnt_demo', 'fp_demo_m12', 1, 'INFLOW', 'SALES_COLLECTION',
        DATE '2026-12-25', 5000000.0000, 'ba_demo_001', '年度合同集中回款',
        TIMESTAMP '2026-12-05 10:00:00'),
       ('fpi_demo_m12_2', 'tnt_demo', 'fp_demo_m12', 2, 'OUTFLOW', 'SUPPLIER_PAYMENT',
        DATE '2026-12-28', 4200000.0000, 'ba_demo_001', '年度采购与税费支出',
        TIMESTAMP '2026-12-05 10:00:00');

INSERT INTO fin_payment_instruction (id, tenant_id, instruction_no, plan_id, direction,
                                     account_id, account_no, counterpart_name, amount,
                                     currency, method, status, bank_ref, bank_message,
                                     fail_reason, executed_at, executed_by, executed_by_name,
                                     created_by, created_by_name, created_at, updated_at)
VALUES ('pi_demo_0001', 'tnt_demo', 'PAY-202612-0001', 'fp_demo_w51', 'PAYMENT',
        'ba_demo_001', '6222020000000001', '神州差旅服务有限公司', 100000.0000, 'CNY',
        'BANK_DIRECT', 'DRAFT', NULL, NULL, NULL, NULL, NULL, NULL,
        'u_caiwu', '陈会计', TIMESTAMP '2026-12-15 09:00:00',
        TIMESTAMP '2026-12-15 09:00:00');

INSERT INTO fin_cash_pool (id, tenant_id, pool_no, name, main_account_id, threshold_amount,
                           status, created_at, updated_at)
VALUES ('cp_demo_001', 'tnt_demo', 'CP-2026-001', '集团资金归集池', 'ba_demo_001',
        200000.0000, 'ACTIVE', TIMESTAMP '2026-01-01 00:00:00',
        TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO fin_cash_pool_member (id, tenant_id, pool_id, account_id, created_at)
VALUES ('cpm_demo_001', 'tnt_demo', 'cp_demo_001', 'ba_demo_002',
        TIMESTAMP '2026-01-01 00:00:00'),
       ('cpm_demo_002', 'tnt_demo', 'cp_demo_001', 'ba_demo_003',
        TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO fin_bill (id, tenant_id, bill_no, bill_type, direction, drawer, amount, currency,
                      issue_date, due_date, status, account_id, remark, created_at, updated_at)
VALUES ('bill_demo_0001', 'tnt_demo', 'BA-202611-0001', 'BANK_ACCEPTANCE', 'RECEIVED',
        '星河科技（北京）有限公司', 500000.0000, 'CNY', DATE '2026-11-20', DATE '2027-03-31',
        'IN_HOUSE', 'ba_demo_001', '客户银行承兑汇票，计划持有至到期',
        TIMESTAMP '2026-11-20 00:00:00', TIMESTAMP '2026-11-20 00:00:00'),
       ('bill_demo_0002', 'tnt_demo', 'CA-202612-0001', 'COMMERCIAL_ACCEPTANCE', 'ISSUED',
        '丰麟云创科技有限公司', 200000.0000, 'CNY', DATE '2026-12-10', DATE '2027-06-10',
        'IN_HOUSE', 'ba_demo_001', '开给供应商的商业承兑汇票',
        TIMESTAMP '2026-12-10 00:00:00', TIMESTAMP '2026-12-10 00:00:00');

-- ---------------------------------------------------------------- 集团合并

INSERT INTO fin_group_entity (id, tenant_id, code, name, parent_code, ownership_pct,
                              consolidation_method, investment_amount, currency, status,
                              sort_order, created_at, updated_at)
VALUES ('ge_demo_parent', 'tnt_demo', 'le_demo', '丰麟云创科技有限公司', NULL, 100.0000,
        'FULL', 0.0000, 'CNY', 'ACTIVE', 1, TIMESTAMP '2026-01-01 00:00:00',
        TIMESTAMP '2026-01-01 00:00:00'),
       ('ge_demo_sub_a', 'tnt_demo', 'le_sub_a', '丰麟云创智造有限公司', 'le_demo', 100.0000,
        'FULL', 1200000.0000, 'CNY', 'ACTIVE', 2, TIMESTAMP '2026-01-01 00:00:00',
        TIMESTAMP '2026-01-01 00:00:00'),
       ('ge_demo_sub_b', 'tnt_demo', 'le_sub_b', '丰麟云创数字科技有限公司', 'le_demo', 80.0000,
        'FULL', 800000.0000, 'CNY', 'ACTIVE', 3, TIMESTAMP '2026-01-01 00:00:00',
        TIMESTAMP '2026-01-01 00:00:00');

-- 主体报表数（2026-11，法定口径）：资产 = 负债 + 权益。
INSERT INTO fin_entity_figure (id, tenant_id, entity_id, period_no, statement, section,
                               line_code, line_name, caliber, amount, created_at)
SELECT 'ef_' || f.entity_key || '_' || f.statement || '_' || f.line_code, 'tnt_demo',
       f.entity_id, '2026-11', f.statement, f.section, f.line_code, f.line_name, 'STATUTORY',
       f.amount, TIMESTAMP '2026-12-05 00:00:00'
FROM (
    SELECT 'parent' AS entity_key, 'ge_demo_parent' AS entity_id, 'BS' AS statement,
           'ASSET_CURRENT' AS section, '1002' AS line_code, '货币资金' AS line_name,
           1500000.0000 AS amount
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'BS', 'ASSET_CURRENT', '1122', '应收账款',
           800000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'BS', 'ASSET_NONCURRENT', '1511', '长期股权投资',
           2000000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'BS', 'LIABILITY_CURRENT', '2202', '应付账款',
           1300000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'BS', 'EQUITY', '4001', '实收资本',
           2500000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'BS', 'EQUITY', '4104', '利润分配',
           500000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'PL', 'REVENUE', '6001', '主营业务收入',
           3000000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'PL', 'COST', '6401', '主营业务成本',
           1800000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'PL', 'EXPENSE', '6602', '管理费用',
           400000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'CF', 'OPERATING', 'CF01', '经营活动现金流量',
           500000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'CF', 'INVESTING', 'CF02', '投资活动现金流量',
           -300000.0000
    UNION ALL SELECT 'parent', 'ge_demo_parent', 'CF', 'FINANCING', 'CF03', '筹资活动现金流量',
           100000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'BS', 'ASSET_CURRENT', '1002', '货币资金',
           400000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'BS', 'ASSET_CURRENT', '1122', '应收账款',
           300000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'BS', 'ASSET_NONCURRENT', '1601', '固定资产',
           600000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'BS', 'LIABILITY_CURRENT', '2202', '应付账款',
           500000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'BS', 'EQUITY', '4001', '实收资本',
           500000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'BS', 'EQUITY', '4104', '利润分配',
           300000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'PL', 'REVENUE', '6001', '主营业务收入',
           1200000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'PL', 'COST', '6401', '主营业务成本',
           700000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'PL', 'EXPENSE', '6602', '管理费用',
           200000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'CF', 'OPERATING', 'CF01', '经营活动现金流量',
           200000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'CF', 'INVESTING', 'CF02', '投资活动现金流量',
           -100000.0000
    UNION ALL SELECT 'sub_a', 'ge_demo_sub_a', 'CF', 'FINANCING', 'CF03', '筹资活动现金流量',
           50000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'BS', 'ASSET_CURRENT', '1002', '货币资金',
           250000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'BS', 'ASSET_CURRENT', '1122', '应收账款',
           150000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'BS', 'ASSET_NONCURRENT', '1601', '固定资产',
           350000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'BS', 'LIABILITY_CURRENT', '2202', '应付账款',
           300000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'BS', 'EQUITY', '4001', '实收资本',
           300000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'BS', 'EQUITY', '4104', '利润分配',
           150000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'PL', 'REVENUE', '6001', '主营业务收入',
           800000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'PL', 'COST', '6401', '主营业务成本',
           500000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'PL', 'EXPENSE', '6602', '管理费用',
           150000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'CF', 'OPERATING', 'CF01', '经营活动现金流量',
           120000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'CF', 'INVESTING', 'CF02', '投资活动现金流量',
           -50000.0000
    UNION ALL SELECT 'sub_b', 'ge_demo_sub_b', 'CF', 'FINANCING', 'CF03', '筹资活动现金流量',
           0.0000
) f;

-- 管理口径：母公司利润表按管理口径列示（含未开票收入），其他主体未单独出具时回落到法定口径。
INSERT INTO fin_entity_figure (id, tenant_id, entity_id, period_no, statement, section,
                               line_code, line_name, caliber, amount, created_at)
SELECT 'ef_parent_mgmt_' || f.line_code, 'tnt_demo', 'ge_demo_parent', '2026-11', 'PL',
       f.section, f.line_code, f.line_name, 'MANAGEMENT', f.amount,
       TIMESTAMP '2026-12-05 00:00:00'
FROM (
    SELECT 'REVENUE' AS section, '6001' AS line_code, '主营业务收入' AS line_name,
           3200000.0000 AS amount
    UNION ALL SELECT 'COST', '6401', '主营业务成本', 1900000.0000
    UNION ALL SELECT 'EXPENSE', '6602', '管理费用', 400000.0000
) f;

-- 内部交易：金额与交易对手确认金额，用于往来对账与抵消。
INSERT INTO fin_internal_transaction (id, tenant_id, period_no, transaction_no, from_entity_id,
                                      to_entity_id, transaction_type, amount,
                                      counterparty_amount, currency, revenue_account,
                                      cost_account, receivable_account, payable_account, status,
                                      description, created_at, updated_at)
VALUES ('it_demo_0001', 'tnt_demo', '2026-11', 'IT-202611-0001', 'ge_demo_parent',
        'ge_demo_sub_a', 'GOODS', 300000.0000, 300000.0000, 'CNY', '6001', '6401', '1122',
        '2202', 'MATCHED', '母公司向智造子公司销售中台组件',
        TIMESTAMP '2026-11-10 00:00:00', TIMESTAMP '2026-11-10 00:00:00'),
       ('it_demo_0002', 'tnt_demo', '2026-11', 'IT-202611-0002', 'ge_demo_sub_a',
        'ge_demo_sub_b', 'SERVICE', 120000.0000, 100000.0000, 'CNY', '6001', '6401', '1122',
        '2202', 'DIFFERENT', '智造子公司向数字子公司提供实施服务，对手少确认 2 万元',
        TIMESTAMP '2026-11-18 00:00:00', TIMESTAMP '2026-11-18 00:00:00'),
       ('it_demo_0003', 'tnt_demo', '2026-11', 'IT-202611-0003', 'ge_demo_parent',
        'ge_demo_sub_b', 'GOODS', 80000.0000, 80000.0000, 'CNY', '6001', '6401', '1122',
        '2202', 'MATCHED', '母公司向数字子公司销售硬件',
        TIMESTAMP '2026-11-25 00:00:00', TIMESTAMP '2026-11-25 00:00:00');

-- 已完成合并批次（2026-10 演示）：两口径合并报表与抵消分录。
INSERT INTO fin_consolidation_run (id, tenant_id, run_no, period_no, calibers, status,
                                   entity_count, elimination_count, total_assets,
                                   total_liabilities, total_equity, revenue, profit,
                                   started_at, completed_at, completed_by, completed_by_name,
                                   remark, created_at, updated_at)
VALUES ('cr_demo_202610', 'tnt_demo', 'CR-202610-001', '2026-10', 'STATUTORY,MANAGEMENT',
        'COMPLETED', 3, 2, 5000000.0000, 1500000.0000, 3500000.0000, 1900000.0000,
        500000.0000, TIMESTAMP '2026-11-05 09:00:00', TIMESTAMP '2026-11-05 09:05:00',
        'u_caiwuzhuguan', '周主管', '2026-10 月度合并报表（演示批次）',
        TIMESTAMP '2026-11-05 09:00:00', TIMESTAMP '2026-11-05 09:05:00');

INSERT INTO fin_elimination_entry (id, tenant_id, run_id, period_no, elimination_type, line_no,
                                   debit_account, debit_account_name, credit_account,
                                   credit_account_name, amount, debit_statement, debit_section,
                                   debit_line_code, debit_line_name, credit_statement,
                                   credit_section, credit_line_code, credit_line_name, source_ref,
                                   description, created_at)
VALUES ('el_demo_0001', 'tnt_demo', 'cr_demo_202610', '2026-10', 'INTERNAL_TRANSACTION', 1,
        '6001', '主营业务收入', '6401', '主营业务成本', 100000.0000, 'PL', 'REVENUE', '6001',
        '主营业务收入', 'PL', 'COST', '6401', '主营业务成本', 'IT-202610-0001',
        '内部销售收入与成本抵消', TIMESTAMP '2026-11-05 09:02:00'),
       ('el_demo_0002', 'tnt_demo', 'cr_demo_202610', '2026-10', 'INTERNAL_BALANCE', 2,
        '2202', '应付账款', '1122', '应收账款', 100000.0000, 'BS', 'LIABILITY_CURRENT', '2202',
        '应付账款', 'BS', 'ASSET_CURRENT', '1122', '应收账款', 'IT-202610-0001',
        '内部往来应收应付抵消', TIMESTAMP '2026-11-05 09:02:00');

INSERT INTO fin_consolidation_statement (id, tenant_id, run_id, period_no, statement, section,
                                         line_code, line_name, caliber, entity_amount,
                                         eliminated_amount, consolidated_amount, created_at)
SELECT 'cs_demo_' || s.row_key || '_' || c.caliber, 'tnt_demo', 'cr_demo_202610', '2026-10', s.stmt, s.sect,
       s.lcode, s.lname, c.caliber, s.amount_entity, s.amount_elim,
       s.amount_entity - s.amount_elim, TIMESTAMP '2026-11-05 09:03:00'
FROM (
    SELECT 'bs_1002' AS row_key, 'BS' AS stmt, 'ASSET_CURRENT' AS sect, '1002' AS lcode,
           '货币资金' AS lname, 4000000.0000 AS amount_entity, 0.0000 AS amount_elim
    UNION ALL SELECT 'bs_1122', 'BS', 'ASSET_CURRENT', '1122', '应收账款', 1100000.0000,
           100000.0000
    UNION ALL SELECT 'bs_2202', 'BS', 'LIABILITY_CURRENT', '2202', '应付账款', 1600000.0000,
           100000.0000
    UNION ALL SELECT 'bs_4001', 'BS', 'EQUITY', '4001', '实收资本', 3000000.0000, 0.0000
    UNION ALL SELECT 'bs_4104', 'BS', 'EQUITY', '4104', '利润分配', 500000.0000, 0.0000
    UNION ALL SELECT 'pl_6001', 'PL', 'REVENUE', '6001', '主营业务收入', 2000000.0000,
           100000.0000
    UNION ALL SELECT 'pl_6401', 'PL', 'COST', '6401', '主营业务成本', 1200000.0000, 100000.0000
    UNION ALL SELECT 'pl_6602', 'PL', 'EXPENSE', '6602', '管理费用', 300000.0000, 0.0000
    UNION ALL SELECT 'cf_01', 'CF', 'OPERATING', 'CF01', '经营活动现金流量', 300000.0000,
           0.0000
    UNION ALL SELECT 'cf_02', 'CF', 'INVESTING', 'CF02', '投资活动现金流量', -100000.0000,
           0.0000
    UNION ALL SELECT 'cf_03', 'CF', 'FINANCING', 'CF03', '筹资活动现金流量', 50000.0000,
           0.0000
) s
CROSS JOIN (SELECT 'STATUTORY' AS caliber UNION ALL SELECT 'MANAGEMENT') c;
