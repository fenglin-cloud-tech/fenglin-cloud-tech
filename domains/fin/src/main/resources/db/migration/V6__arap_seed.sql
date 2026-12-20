-- 应收应付演示种子：往来单位主数据（客户/供应商各 6 家）、销售发票 8 张、收款单 5 笔、
-- 采购发票 8 张、付款单 5 笔及核销/催收记录，覆盖未到期、1-30、31-60、61-90、90 天以上
-- 五个账龄区间，并包含部分收款/付款与预付款场景。
--
-- 说明：种子凭证编号留空，历史导入单据不重复生成总账凭证；新建单据通过接口生成凭证。

-- 预付款科目（应付预付场景）：1123 预付账款，资产类借方，两个演示租户各一套。
INSERT INTO fin_account (id, tenant_id, code, name, parent_id, level_no, account_type,
                         balance_direction, auxiliary_dims, status, sort_order,
                         created_at, updated_at)
SELECT t.tenant_id || '_a_1123', t.tenant_id, '1123', '预付账款', NULL, 1, 'ASSET',
       'DEBIT', NULL, 'ACTIVE', 45,
       TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

-- ---------------------------------------------------------------- 往来单位

INSERT INTO fin_business_partner (id, tenant_id, partner_type, code, name, tax_no, credit_limit,
                                  credit_days, contact_name, contact_phone, contact_email,
                                  status, source_system, remark, created_at, updated_at)
SELECT t.tenant_id || '_bp_' || p.code, t.tenant_id, p.partner_type, p.code, p.name, p.tax_no,
       p.credit_limit, p.credit_days, p.contact_name, p.contact_phone, p.contact_email,
       p.status, 'FIN', 'P1 财务往来主数据，待 CRM/SCM 主数据接管后按编码迁移',
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'CUSTOMER' AS partner_type, 'CUST-001' AS code, '星河科技（北京）有限公司' AS name,
           '91110108MA01AR001A' AS tax_no, 2000000.0000 AS credit_limit, 30 AS credit_days,
           '王磊' AS contact_name, '13800001001' AS contact_phone,
           'wanglei@xinghe.example.com' AS contact_email, 'ACTIVE' AS status
    UNION ALL SELECT 'CUSTOMER', 'CUST-002', '云海智能制造股份有限公司',
           '91310115MA1K2B002B', 1500000.0000, 45, '李静', '13800001002',
           'lijing@yunhai.example.com', 'ACTIVE'
    UNION ALL SELECT 'CUSTOMER', 'CUST-003', '恒信商贸（上海）有限公司',
           '91310104MA1G3C003C', 800000.0000, 30, '赵鹏', '13800001003',
           'zhaopeng@hengxin.example.com', 'ACTIVE'
    UNION ALL SELECT 'CUSTOMER', 'CUST-004', '蓝湾数字科技（深圳）有限公司',
           '91440300MA5D4D004D', 3000000.0000, 60, '陈曦', '13800001004',
           'chenxi@lanwan.example.com', 'ACTIVE'
    UNION ALL SELECT 'CUSTOMER', 'CUST-005', '中科智联信息技术有限公司',
           '91110105MA01E5E005E', 1200000.0000, 30, '周敏', '13800001005',
           'zhoumin@zhongke.example.com', 'ACTIVE'
    UNION ALL SELECT 'CUSTOMER', 'CUST-006', '远东能源集团股份有限公司',
           '91310000MA1F6F006F', 5000000.0000, 90, '孙浩', '13800001006',
           'sunhao@yuandong.example.com', 'ACTIVE'
    UNION ALL SELECT 'SUPPLIER', 'SUP-001', '华为云计算技术有限公司',
           '91440300MA5G7G007G', 5000000.0000, 30, '刘峰', '13900002001',
           'liufeng@huaweicloud.example.com', 'ACTIVE'
    UNION ALL SELECT 'SUPPLIER', 'SUP-002', '阿里云计算有限公司',
           '91330106MA2H8H008H', 4000000.0000, 30, '吴倩', '13900002002',
           'wuqian@aliyun.example.com', 'ACTIVE'
    UNION ALL SELECT 'SUPPLIER', 'SUP-003', '京东企业购供应链有限公司',
           '91110302MA01J9J009J', 2000000.0000, 45, '郑凯', '13900002003',
           'zhengkai@jd.example.com', 'ACTIVE'
    UNION ALL SELECT 'SUPPLIER', 'SUP-004', '上海聚力办公设备有限公司',
           '91310112MA1K0K010K', 600000.0000, 30, '冯雪', '13900002004',
           'fengxue@juli.example.com', 'ACTIVE'
    UNION ALL SELECT 'SUPPLIER', 'SUP-005', '神州差旅服务有限公司',
           '91110108MA01L1L011L', 900000.0000, 30, '许强', '13900002005',
           'xuqiang@shenzhou.example.com', 'ACTIVE'
    UNION ALL SELECT 'SUPPLIER', 'SUP-006', '中软国际科技服务有限公司',
           '91110108MA01M2M012M', 3000000.0000, 60, '何琳', '13900002006',
           'helin@chinasoft.example.com', 'DISABLED'
) p;

-- ---------------------------------------------------------------- 应收发票

INSERT INTO fin_ar_invoice (id, tenant_id, invoice_no, invoice_date, due_date, customer_id,
                            customer_code, customer_name, source, source_ref, contract_no,
                            currency, amount_net, tax_rate, tax_amount, total_amount,
                            received_amount, outstanding_amount, status, revenue_status,
                            revenue_recognized_at, revenue_voucher_id, revenue_voucher_no,
                            credit_overridden, description, created_by, created_by_name,
                            issued_by, issued_by_name, issued_at, created_at, updated_at)
SELECT 'ari_demo_' || i.seq, 'tnt_demo', i.invoice_no, i.invoice_date, i.due_date,
       'tnt_demo_bp_' || i.customer_code,
       b.code, b.name, i.source, i.source_ref, i.contract_no, 'CNY',
       i.amount_net, 0.130000, i.tax_amount, i.total_amount, i.received_amount,
       i.total_amount - i.received_amount, i.status,
       CASE WHEN i.status = 'DRAFT' THEN 'UNRECOGNIZED' ELSE 'RECOGNIZED' END,
       CASE WHEN i.status = 'DRAFT' THEN NULL ELSE TIMESTAMP '2026-12-01 00:00:00' END,
       NULL, NULL, FALSE, i.description, 'system', '历史数据导入', 'system', '历史数据导入',
       CASE WHEN i.status = 'DRAFT' THEN NULL ELSE TIMESTAMP '2026-12-01 00:00:00' END,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (
    SELECT '0001' AS seq, 'AR-202612-0001' AS invoice_no, DATE '2026-12-05' AS invoice_date,
           DATE '2027-01-04' AS due_date, 'CUST-001' AS customer_code, 'MANUAL' AS source,
           CAST(NULL AS VARCHAR(64)) AS source_ref, CAST(NULL AS VARCHAR(64)) AS contract_no,
           100000.0000 AS amount_net, 13000.0000 AS tax_amount, 113000.0000 AS total_amount,
           0.0000 AS received_amount, 'ISSUED' AS status, '年度平台服务费' AS description
    UNION ALL SELECT '0002', 'AR-202611-0001', DATE '2026-11-20', DATE '2026-12-20',
           'CUST-002', 'CONTRACT', 'CTR-2026-011', 'CTR-2026-011', 50000.0000, 6500.0000,
           56500.0000, 0.0000, 'ISSUED', '智能制造中台实施服务'
    UNION ALL SELECT '0003', 'AR-202611-0002', DATE '2026-11-01', DATE '2026-11-30',
           'CUST-003', 'MANUAL', NULL, NULL, 30000.0000, 3900.0000, 33900.0000,
           10000.0000, 'PARTIALLY_RECEIVED', '供应链协同模块订阅费'
    UNION ALL SELECT '0004', 'AR-202610-0001', DATE '2026-10-15', DATE '2026-11-14',
           'CUST-004', 'CONTRACT', 'CTR-2026-007', 'CTR-2026-007', 120000.0000, 15600.0000,
           135600.0000, 0.0000, 'ISSUED', '数据中台一期验收款'
    UNION ALL SELECT '0005', 'AR-202609-0001', DATE '2026-09-20', DATE '2026-10-20',
           'CUST-001', 'MANUAL', NULL, NULL, 60000.0000, 7800.0000, 67800.0000,
           0.0000, 'ISSUED', '运维支持服务费'
    UNION ALL SELECT '0006', 'AR-202608-0001', DATE '2026-08-10', DATE '2026-09-09',
           'CUST-005', 'CONTRACT', 'CTR-2026-003', 'CTR-2026-003', 80000.0000, 10400.0000,
           90400.0000, 30000.0000, 'PARTIALLY_RECEIVED', '协同办公平台实施款'
    UNION ALL SELECT '0007', 'AR-202607-0001', DATE '2026-07-15', DATE '2026-08-14',
           'CUST-006', 'MANUAL', NULL, NULL, 100000.0000, 13000.0000, 113000.0000,
           0.0000, 'ISSUED', '能源数据治理咨询服务'
    UNION ALL SELECT '0008', 'AR-202612-0002', DATE '2026-12-01', DATE '2026-12-31',
           'CUST-002', 'MANUAL', NULL, NULL, 20000.0000, 2600.0000, 22600.0000,
           22600.0000, 'SETTLED', '移动端许可费'
) i
JOIN fin_business_partner b ON b.tenant_id = 'tnt_demo' AND b.code = i.customer_code;

-- ---------------------------------------------------------------- 收款单与核销

INSERT INTO fin_ar_receipt (id, tenant_id, receipt_no, receipt_date, customer_id, customer_code,
                            customer_name, currency, amount, allocated_amount, unallocated_amount,
                            method, reference_no, status, voucher_id, voucher_no, remark,
                            created_by, created_by_name, registered_by, registered_by_name,
                            registered_at, created_at, updated_at)
SELECT 'arr_demo_' || r.seq, 'tnt_demo', r.receipt_no, r.receipt_date,
       'tnt_demo_bp_' || r.customer_code, b.code, b.name, 'CNY', r.amount, r.allocated_amount,
       r.amount - r.allocated_amount, r.method, r.reference_no, r.status, NULL, NULL,
       r.remark, 'system', '历史数据导入', 'system', '历史数据导入',
       CASE WHEN r.status = 'DRAFT' THEN NULL ELSE TIMESTAMP '2026-12-01 00:00:00' END,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (
    SELECT '0001' AS seq, 'SK-202611-0001' AS receipt_no, DATE '2026-11-10' AS receipt_date,
           'CUST-003' AS customer_code, 10000.0000 AS amount, 10000.0000 AS allocated_amount,
           'BANK' AS method, 'PAY-20261110-001' AS reference_no, 'ALLOCATED' AS status,
           '供应链协同模块首期收款' AS remark
    UNION ALL SELECT '0002', 'SK-202611-0002', DATE '2026-11-25', 'CUST-005', 30000.0000,
           30000.0000, 'BANK', 'PAY-20261125-001', 'ALLOCATED', '协同办公平台实施首款'
    UNION ALL SELECT '0003', 'SK-202612-0001', DATE '2026-12-02', 'CUST-002', 22600.0000,
           22600.0000, 'BANK', 'PAY-20261202-001', 'ALLOCATED', '移动端许可费全额收款'
    UNION ALL SELECT '0004', 'SK-202612-0002', DATE '2026-12-08', 'CUST-001', 12000.0000,
           0.0000, 'BANK', 'PAY-20261208-001', 'CONFIRMED', '预收款待核销'
    UNION ALL SELECT '0005', 'SK-202612-0003', DATE '2026-12-15', 'CUST-004', 8000.0000,
           0.0000, 'CASH', 'CASH-20261215-001', 'DRAFT', '现金收款草稿'
) r
JOIN fin_business_partner b ON b.tenant_id = 'tnt_demo' AND b.code = r.customer_code;

INSERT INTO fin_ar_allocation (id, tenant_id, receipt_id, invoice_id, amount, allocated_by,
                               allocated_by_name, allocated_at, created_at)
VALUES ('arl_demo_0001', 'tnt_demo', 'arr_demo_0001', 'ari_demo_0003', 10000.0000,
        'system', '历史数据导入', TIMESTAMP '2026-11-10 00:00:00', TIMESTAMP '2026-11-10 00:00:00'),
       ('arl_demo_0002', 'tnt_demo', 'arr_demo_0002', 'ari_demo_0006', 30000.0000,
        'system', '历史数据导入', TIMESTAMP '2026-11-25 00:00:00', TIMESTAMP '2026-11-25 00:00:00'),
       ('arl_demo_0003', 'tnt_demo', 'arr_demo_0003', 'ari_demo_0008', 22600.0000,
        'system', '历史数据导入', TIMESTAMP '2026-12-02 00:00:00', TIMESTAMP '2026-12-02 00:00:00');

INSERT INTO fin_ar_dunning (id, tenant_id, invoice_id, level, channel, note, reminded_by,
                            reminded_by_name, reminded_at, created_at)
VALUES ('dun_demo_0001', 'tnt_demo', 'ari_demo_0007', 'LEVEL_3', 'PHONE',
        '超期 118 天，已电话联系客户财务负责人', 'u_caiwu', '陈会计',
        TIMESTAMP '2026-12-10 10:00:00', TIMESTAMP '2026-12-10 10:00:00'),
       ('dun_demo_0002', 'tnt_demo', 'ari_demo_0006', 'LEVEL_2', 'EMAIL',
        '超期 94 天，已发送对账与催收函', 'u_caiwu', '陈会计',
        TIMESTAMP '2026-12-12 14:00:00', TIMESTAMP '2026-12-12 14:00:00');

-- ---------------------------------------------------------------- 应付发票

INSERT INTO fin_ap_invoice (id, tenant_id, invoice_no, invoice_date, due_date, supplier_id,
                            supplier_code, supplier_name, source, source_ref, currency,
                            amount_net, tax_rate, tax_amount, total_amount, paid_amount,
                            outstanding_amount, expense_account_code, status, voucher_id,
                            voucher_no, description, created_by, created_by_name,
                            registered_by, registered_by_name, registered_at, created_at,
                            updated_at)
SELECT 'api_demo_' || i.seq, 'tnt_demo', i.invoice_no, i.invoice_date, i.due_date,
       'tnt_demo_bp_' || i.supplier_code, b.code, b.name, i.source, i.source_ref, 'CNY',
       i.amount_net, 0.130000, i.tax_amount, i.total_amount, i.paid_amount,
       i.total_amount - i.paid_amount, i.expense_account_code, i.status, NULL, NULL,
       i.description, 'system', '历史数据导入', 'system', '历史数据导入',
       CASE WHEN i.status = 'DRAFT' THEN NULL ELSE TIMESTAMP '2026-12-01 00:00:00' END,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (
    SELECT '0001' AS seq, 'AP-202612-0001' AS invoice_no, DATE '2026-12-03' AS invoice_date,
           DATE '2027-01-02' AS due_date, 'SUP-001' AS supplier_code, 'MANUAL' AS source,
           CAST(NULL AS VARCHAR(64)) AS source_ref, 40000.0000 AS amount_net,
           5200.0000 AS tax_amount, 45200.0000 AS total_amount, 0.0000 AS paid_amount,
           '660204' AS expense_account_code, 'REGISTERED' AS status,
           '云服务器年度采购' AS description
    UNION ALL SELECT '0002', 'AP-202611-0001', DATE '2026-11-18', DATE '2026-12-18',
           'SUP-002', 'CONTRACT', 'CTR-2026-018', 25000.0000, 3250.0000, 28250.0000,
           10000.0000, '660204', 'PARTIALLY_PAID', '云数据库服务合同首付款'
    UNION ALL SELECT '0003', 'AP-202611-0002', DATE '2026-11-02', DATE '2026-12-02',
           'SUP-003', 'MANUAL', NULL, 15000.0000, 1950.0000, 16950.0000,
           0.0000, '660205', 'REGISTERED', '办公设备批量采购'
    UNION ALL SELECT '0004', 'AP-202610-0001', DATE '2026-10-12', DATE '2026-11-11',
           'SUP-004', 'MANUAL', NULL, 10000.0000, 1300.0000, 11300.0000,
           0.0000, '660205', 'REGISTERED', '打印设备与耗材'
    UNION ALL SELECT '0005', 'AP-202609-0001', DATE '2026-09-15', DATE '2026-10-15',
           'SUP-005', 'EXPENSE', 'EXP202609150001', 20000.0000, 2600.0000, 22600.0000,
           0.0000, '660201', 'REGISTERED', '九月差旅服务结算'
    UNION ALL SELECT '0006', 'AP-202608-0001', DATE '2026-08-08', DATE '2026-09-07',
           'SUP-006', 'CONTRACT', 'CTR-2026-005', 50000.0000, 6500.0000, 56500.0000,
           20000.0000, '660204', 'PARTIALLY_PAID', '外包开发服务进度款'
    UNION ALL SELECT '0007', 'AP-202607-0001', DATE '2026-07-10', DATE '2026-08-09',
           'SUP-001', 'MANUAL', NULL, 30000.0000, 3900.0000, 33900.0000,
           0.0000, '660204', 'REGISTERED', '网络专线年度费用'
    UNION ALL SELECT '0008', 'AP-202612-0002', DATE '2026-12-06', DATE '2026-12-31',
           'SUP-002', 'EXPENSE', 'EXP202612010001', 8000.0000, 1040.0000, 9040.0000,
           9040.0000, '660204', 'SETTLED', '对象存储费用报销结算'
) i
JOIN fin_business_partner b ON b.tenant_id = 'tnt_demo' AND b.code = i.supplier_code;

-- ---------------------------------------------------------------- 付款单与核销

INSERT INTO fin_ap_payment (id, tenant_id, payment_no, payment_date, supplier_id, supplier_code,
                            supplier_name, currency, amount, allocated_amount,
                            unallocated_amount, payment_type, method, reference_no, status,
                            voucher_id, voucher_no, remark, created_by, created_by_name,
                            paid_by, paid_by_name, paid_at, created_at, updated_at)
SELECT 'app_demo_' || p.seq, 'tnt_demo', p.payment_no, p.payment_date,
       'tnt_demo_bp_' || p.supplier_code, b.code, b.name, 'CNY', p.amount, p.allocated_amount,
       p.amount - p.allocated_amount, p.payment_type, p.method, p.reference_no, p.status,
       NULL, NULL, p.remark, 'system', '历史数据导入', 'system', '历史数据导入',
       CASE WHEN p.status = 'DRAFT' THEN NULL ELSE TIMESTAMP '2026-12-01 00:00:00' END,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (
    SELECT '0001' AS seq, 'FK-202611-0001' AS payment_no, DATE '2026-11-20' AS payment_date,
           'SUP-002' AS supplier_code, 10000.0000 AS amount, 10000.0000 AS allocated_amount,
           'NORMAL' AS payment_type, 'BANK' AS method, 'TRF-20261120-001' AS reference_no,
           'PARTIALLY_ALLOCATED' AS status, '云数据库合同首付款' AS remark
    UNION ALL SELECT '0002', 'FK-202612-0001', DATE '2026-12-05', 'SUP-006', 20000.0000,
           20000.0000, 'NORMAL', 'BANK', 'TRF-20261205-001', 'PARTIALLY_ALLOCATED',
           '外包开发进度款'
    UNION ALL SELECT '0003', 'FK-202612-0002', DATE '2026-12-06', 'SUP-002', 9040.0000,
           9040.0000, 'NORMAL', 'BANK', 'TRF-20261206-001', 'ALLOCATED', '对象存储费用结算'
    UNION ALL SELECT '0004', 'FK-202612-0003', DATE '2026-12-10', 'SUP-003', 15000.0000,
           0.0000, 'PREPAYMENT', 'BANK', 'TRF-20261210-001', 'CONFIRMED', '办公设备预付款'
    UNION ALL SELECT '0005', 'FK-202612-0004', DATE '2026-12-12', 'SUP-001', 5000.0000,
           0.0000, 'NORMAL', 'BANK', 'TRF-20261212-001', 'DRAFT', '网络费用付款草稿'
) p
JOIN fin_business_partner b ON b.tenant_id = 'tnt_demo' AND b.code = p.supplier_code;

INSERT INTO fin_ap_allocation (id, tenant_id, payment_id, invoice_id, amount, offset_voucher_id,
                               offset_voucher_no, allocated_by, allocated_by_name, allocated_at,
                               created_at)
VALUES ('apl_demo_0001', 'tnt_demo', 'app_demo_0001', 'api_demo_0002', 10000.0000, NULL, NULL,
        'system', '历史数据导入', TIMESTAMP '2026-11-20 00:00:00', TIMESTAMP '2026-11-20 00:00:00'),
       ('apl_demo_0002', 'tnt_demo', 'app_demo_0002', 'api_demo_0006', 20000.0000, NULL, NULL,
        'system', '历史数据导入', TIMESTAMP '2026-12-05 00:00:00', TIMESTAMP '2026-12-05 00:00:00'),
       ('apl_demo_0003', 'tnt_demo', 'app_demo_0003', 'api_demo_0008', 9040.0000, NULL, NULL,
        'system', '历史数据导入', TIMESTAMP '2026-12-06 00:00:00', TIMESTAMP '2026-12-06 00:00:00');
