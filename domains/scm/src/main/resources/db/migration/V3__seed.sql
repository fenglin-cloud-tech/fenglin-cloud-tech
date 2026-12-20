-- 供应链演示种子数据：覆盖供应商准入/评分、请购 → 询价 → 订单 → 收货/退货、
-- 仓库库位与物料、库存出入/调拨/盘点差异、移动加权平均成本、安全库存预警。
-- 两个演示租户（tnt_demo / tnt_second）数据独立，用于跨租户隔离验证。

-- ---------------------------------------------------------------- 供应商分类

INSERT INTO scm_supplier_category (id, tenant_id, code, name, status, sort_order, created_at, updated_at) VALUES
 ('supcat_demo_raw', 'tnt_demo', 'SUP-RAW', '原材料', 'ACTIVE', 10,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('supcat_demo_it', 'tnt_demo', 'SUP-IT', '信息技术', 'ACTIVE', 20,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('supcat_demo_log', 'tnt_demo', 'SUP-LOG', '物流服务', 'ACTIVE', 30,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('supcat_demo_off', 'tnt_demo', 'SUP-OFF', '办公用品', 'ACTIVE', 40,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('supcat_second_raw', 'tnt_second', 'SUP-RAW', '原材料', 'ACTIVE', 10,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('supcat_second_off', 'tnt_second', 'SUP-OFF', '办公用品', 'ACTIVE', 20,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

-- ---------------------------------------------------------------- 供应商

INSERT INTO scm_supplier (id, tenant_id, code, name, category_id, category_code, category_name,
    level, status, tax_no, contact_name, contact_phone, contact_email, address, bank_name,
    bank_account, payment_terms, currency, remark, created_by, submitted_by, submitted_at,
    approved_by, approved_at, reject_reason, freeze_reason, blacklist_reason, created_at, updated_at) VALUES
 ('sup_demo_001', 'tnt_demo', 'SUP-2026-0001', '华东精工材料有限公司', 'supcat_demo_raw', 'SUP-RAW',
  '原材料', 'STRATEGIC', 'APPROVED', '91310000MA1FL00101', '周明', '021-60001001',
  'zhouming@hdjg.example.com', '上海市嘉定区工业路 88 号', '中国工商银行上海分行',
  '1001 2200 3300 4400', '月结 60 天', 'CNY', '核心钢板与型材战略供应商',
  'u_demo_buyer', 'u_demo_buyer', TIMESTAMP '2026-12-02 09:00:00',
  'u_demo_manager', TIMESTAMP '2026-12-03 10:30:00', NULL, NULL, NULL,
  TIMESTAMP '2026-12-01 09:00:00', TIMESTAMP '2026-12-03 10:30:00'),
 ('sup_demo_002', 'tnt_demo', 'SUP-2026-0002', '云启信息技术有限公司', 'supcat_demo_it', 'SUP-IT',
  '信息技术', 'KEY', 'APPROVED', '91310000MA1FL00102', '林岚', '021-60001002',
  'linlan@yunqi.example.com', '上海市浦东新区张江路 66 号', '招商银行上海分行',
  '6225 8800 1122 3344', '月结 30 天', 'CNY', '网络设备与工业交换机供应商',
  'u_demo_buyer', 'u_demo_buyer', TIMESTAMP '2026-12-02 09:10:00',
  'u_demo_manager', TIMESTAMP '2026-12-03 10:40:00', NULL, NULL, NULL,
  TIMESTAMP '2026-12-01 09:10:00', TIMESTAMP '2026-12-03 10:40:00'),
 ('sup_demo_003', 'tnt_demo', 'SUP-2026-0003', '顺达物流服务有限公司', 'supcat_demo_log', 'SUP-LOG',
  '物流服务', 'GENERAL', 'APPROVED', '91310000MA1FL00103', '钱峰', '021-60001003',
  'qianfeng@shunda.example.com', '上海市青浦区物流大道 18 号', '中国银行上海分行',
  '4550 6677 8899 0001', '月结 45 天', 'CNY', '干线运输与仓储服务',
  'u_demo_buyer', 'u_demo_buyer', TIMESTAMP '2026-12-02 09:20:00',
  'u_demo_manager', TIMESTAMP '2026-12-03 10:50:00', NULL, NULL, NULL,
  TIMESTAMP '2026-12-01 09:20:00', TIMESTAMP '2026-12-03 10:50:00'),
 ('sup_demo_004', 'tnt_demo', 'SUP-2026-0004', '立信办公用品有限公司', 'supcat_demo_off', 'SUP-OFF',
  '办公用品', 'TEMPORARY', 'PENDING', '91310000MA1FL00104', '许婧', '021-60001004',
  'xujing@lixin.example.com', '上海市静安区商务路 5 号', '交通银行上海分行',
  '3100 1122 3344 5566', '现结', 'CNY', '行政办公用品新供应商，待准入审核',
  'u_demo_buyer', 'u_demo_buyer', TIMESTAMP '2026-12-15 14:00:00',
  NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-14 14:00:00', TIMESTAMP '2026-12-15 14:00:00'),
 ('sup_demo_005', 'tnt_demo', 'SUP-2026-0005', '宏远包装材料有限公司', 'supcat_demo_raw', 'SUP-RAW',
  '原材料', 'TEMPORARY', 'FROZEN', '91310000MA1FL00105', '孙宏', '021-60001005',
  'sunhong@hongyuan.example.com', '上海市松江区包装路 21 号', '中国建设银行上海分行',
  '3300 7788 9900 1122', '月结 30 天', 'CNY', '交付延期整改中',
  'u_demo_buyer', 'u_demo_buyer', TIMESTAMP '2026-11-20 09:00:00',
  'u_demo_manager', TIMESTAMP '2026-11-21 09:00:00', NULL, '连续两批交付延期，暂停下单',
  NULL, TIMESTAMP '2026-11-19 09:00:00', TIMESTAMP '2026-12-08 09:00:00'),
 ('sup_demo_006', 'tnt_demo', 'SUP-2026-0006', '新元电子科技有限公司', 'supcat_demo_it', 'SUP-IT',
  '信息技术', 'TEMPORARY', 'BLACKLISTED', '91310000MA1FL00106', '郑凯', '021-60001006',
  'zhengkai@xinyuan.example.com', '上海市闵行区电子路 9 号', '浦发银行上海分行',
  '9800 1122 3344 5566', '现结', 'CNY', '质量事故列入黑名单',
  'u_demo_buyer', 'u_demo_buyer', TIMESTAMP '2026-10-10 09:00:00',
  'u_demo_manager', TIMESTAMP '2026-10-11 09:00:00', NULL, NULL,
  '来料批次性质量事故，暂停合作', TIMESTAMP '2026-10-09 09:00:00', TIMESTAMP '2026-11-01 09:00:00'),
 ('sup_second_001', 'tnt_second', 'SUP-2026-0001', '制造基地原料供应商', 'supcat_second_raw',
  'SUP-RAW', '原材料', 'KEY', 'APPROVED', '91320000MA1MF00101', '赵强', '0512-60001001',
  'zhaoqiang@mfg.example.com', '苏州市工业园区制造路 1 号', '中国农业银行苏州分行',
  '1000 2233 4455 6677', '月结 60 天', 'CNY', '制造基地注塑件供应商',
  'u_second_buyer', 'u_second_buyer', TIMESTAMP '2026-12-02 09:00:00',
  'u_second_manager', TIMESTAMP '2026-12-03 09:00:00', NULL, NULL, NULL,
  TIMESTAMP '2026-12-01 09:00:00', TIMESTAMP '2026-12-03 09:00:00'),
 ('sup_second_002', 'tnt_second', 'SUP-2026-0002', '制造基地办公用品商', 'supcat_second_off',
  'SUP-OFF', '办公用品', 'TEMPORARY', 'PENDING', '91320000MA1MF00102', '吴敏', '0512-60001002',
  'wumin@mfg.example.com', '苏州市工业园区办公路 8 号', '中国银行苏州分行',
  '2200 3344 5566 7788', '现结', 'CNY', '待准入审核',
  'u_second_buyer', 'u_second_buyer', TIMESTAMP '2026-12-16 10:00:00',
  NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-15 10:00:00', TIMESTAMP '2026-12-16 10:00:00');

-- 资质附件元数据（仅文件引用，不存二进制）

INSERT INTO scm_supplier_qualification (id, tenant_id, supplier_id, type, name, file_ref, file_name,
    issued_at, expires_at, status, remark, created_at, updated_at) VALUES
 ('supq_demo_001', 'tnt_demo', 'sup_demo_001', 'BUSINESS_LICENSE', '营业执照',
  'oss://fl-scm/tnt_demo/sup-2026-0001/license.pdf', '营业执照.pdf', DATE '2018-03-01',
  DATE '2038-02-28', 'VALID', '统一社会信用代码证照', TIMESTAMP '2026-12-02 09:30:00',
  TIMESTAMP '2026-12-02 09:30:00'),
 ('supq_demo_002', 'tnt_demo', 'sup_demo_001', 'QUALITY_CERT', 'ISO9001 质量体系认证',
  'oss://fl-scm/tnt_demo/sup-2026-0001/iso9001.pdf', 'ISO9001.pdf', DATE '2024-06-01',
  DATE '2027-05-31', 'VALID', '质量体系年度审核通过', TIMESTAMP '2026-12-02 09:35:00',
  TIMESTAMP '2026-12-02 09:35:00'),
 ('supq_demo_003', 'tnt_demo', 'sup_demo_002', 'SOFTWARE_CERT', '软件企业认定证书',
  'oss://fl-scm/tnt_demo/sup-2026-0002/software.pdf', '软件企业认定.pdf', DATE '2023-01-10',
  DATE '2026-01-09', 'EXPIRED', '需在续约前更新', TIMESTAMP '2026-12-02 09:40:00',
  TIMESTAMP '2026-12-02 09:40:00'),
 ('supq_second_001', 'tnt_second', 'sup_second_001', 'BUSINESS_LICENSE', '营业执照',
  'oss://fl-scm/tnt_second/sup-2026-0001/license.pdf', '营业执照.pdf', DATE '2019-05-01',
  DATE '2039-04-30', 'VALID', NULL, TIMESTAMP '2026-12-02 09:30:00',
  TIMESTAMP '2026-12-02 09:30:00');

-- 供应商绩效评估（交付 30% + 质量 30% + 价格 20% + 服务 20%）

INSERT INTO scm_supplier_evaluation (id, tenant_id, supplier_id, period_no, delivery_score,
    quality_score, price_score, service_score, total_score, grade, evaluator, evaluated_at,
    remark, created_at) VALUES
 ('supe_demo_001', 'tnt_demo', 'sup_demo_001', '2026-Q3', 92.00, 88.00, 85.00, 90.00,
  88.90, 'A', '采购部', TIMESTAMP '2026-10-08 10:00:00', '交付稳定，质量表现良好',
  TIMESTAMP '2026-10-08 10:00:00'),
 ('supe_demo_002', 'tnt_demo', 'sup_demo_002', '2026-Q3', 80.00, 85.00, 78.00, 82.00,
  81.50, 'A', '采购部', TIMESTAMP '2026-10-08 10:05:00', '服务响应及时，价格仍有优化空间',
  TIMESTAMP '2026-10-08 10:05:00'),
 ('supe_demo_003', 'tnt_demo', 'sup_demo_003', '2026-Q3', 70.00, 72.00, 75.00, 68.00,
  71.20, 'B', '采购部', TIMESTAMP '2026-10-08 10:10:00', '旺季运力紧张导致时效波动',
  TIMESTAMP '2026-10-08 10:10:00'),
 ('supe_second_001', 'tnt_second', 'sup_second_001', '2026-Q3', 85.00, 86.00, 84.00, 88.00,
  85.70, 'A', '制造基地采购', TIMESTAMP '2026-10-09 10:00:00', NULL,
  TIMESTAMP '2026-10-09 10:00:00');

-- ---------------------------------------------------------------- 仓库、库位与物料

INSERT INTO scm_warehouse (id, tenant_id, code, name, address, manager, status, created_at, updated_at) VALUES
 ('wh_demo_001', 'tnt_demo', 'WH-SH', '上海中心仓', '上海市青浦区物流大道 88 号', '陈仓', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wh_demo_002', 'tnt_demo', 'WH-SZ', '苏州工厂仓', '苏州市工业园区制造路 9 号', '顾储', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wh_second_001', 'tnt_second', 'WH-MFG', '制造基地仓', '苏州市工业园区制造路 1 号', '赵仓', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO scm_location (id, tenant_id, warehouse_id, code, name, status, created_at, updated_at) VALUES
 ('loc_demo_101', 'tnt_demo', 'wh_demo_001', 'A-01-01', 'A 区 01 排 01 位', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('loc_demo_102', 'tnt_demo', 'wh_demo_001', 'A-02-01', 'A 区 02 排 01 位', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('loc_demo_201', 'tnt_demo', 'wh_demo_002', 'B-01-01', 'B 区 01 排 01 位', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('loc_second_101', 'tnt_second', 'wh_second_001', 'C-01-01', 'C 区 01 排 01 位', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO scm_material (id, tenant_id, sku, name, spec, unit, category, batch_managed,
    safety_stock, status, created_at, updated_at) VALUES
 ('mat_demo_001', 'tnt_demo', 'SKU-RAW-001', '冷轧钢板', '1.2mm', '张', '原材料', TRUE,
  100.0000, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_002', 'tnt_demo', 'SKU-RAW-002', '铝合金型材', '6063', '米', '原材料', TRUE,
  200.0000, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_003', 'tnt_demo', 'SKU-PKG-001', '瓦楞纸箱', '600x400x300', '个', '包装', TRUE,
  500.0000, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_004', 'tnt_demo', 'SKU-IT-001', '工业交换机', '24 口', '台', 'IT 设备', FALSE,
  10.0000, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_005', 'tnt_demo', 'SKU-OFF-001', 'A4 复印纸', '70g', '箱', '办公用品', FALSE,
  20.0000, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_second_001', 'tnt_second', 'SKU-MFG-001', '注塑件 A', 'PA66', '个', '原材料', TRUE,
  300.0000, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_second_002', 'tnt_second', 'SKU-MFG-002', '包装膜', 'PE 缠绕膜', '卷', '包装', TRUE,
  50.0000, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

-- ---------------------------------------------------------------- 库存余额

INSERT INTO scm_stock (id, tenant_id, warehouse_id, location_id, material_id, material_code,
    material_name, unit, batch_no, quantity, reserved_quantity, avg_cost, created_at, updated_at) VALUES
 ('stk_demo_001', 'tnt_demo', 'wh_demo_001', 'loc_demo_101', 'mat_demo_001', 'SKU-RAW-001',
  '冷轧钢板', '张', 'B20261201', 498.0000, 20.0000, 12.5000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('stk_demo_002', 'tnt_demo', 'wh_demo_001', 'loc_demo_102', 'mat_demo_002', 'SKU-RAW-002',
  '铝合金型材', '米', 'AL202612', 800.0000, 0.0000, 18.0000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('stk_demo_003', 'tnt_demo', 'wh_demo_001', 'loc_demo_102', 'mat_demo_003', 'SKU-PKG-001',
  '瓦楞纸箱', '个', '', 1203.0000, 0.0000, 3.2000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('stk_demo_004', 'tnt_demo', 'wh_demo_002', 'loc_demo_201', 'mat_demo_001', 'SKU-RAW-001',
  '冷轧钢板', '张', 'B20261202', 200.0000, 0.0000, 12.8000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('stk_demo_005', 'tnt_demo', 'wh_demo_002', 'loc_demo_201', 'mat_demo_004', 'SKU-IT-001',
  '工业交换机', '台', '', 18.0000, 0.0000, 1500.0000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('stk_demo_006', 'tnt_demo', 'wh_demo_002', 'loc_demo_201', 'mat_demo_005', 'SKU-OFF-001',
  'A4 复印纸', '箱', '', 15.0000, 0.0000, 120.0000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('stk_second_001', 'tnt_second', 'wh_second_001', 'loc_second_101', 'mat_second_001',
  'SKU-MFG-001', '注塑件 A', '个', 'MFG202612', 600.0000, 0.0000, 5.5000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('stk_second_002', 'tnt_second', 'wh_second_001', 'loc_second_101', 'mat_second_002',
  'SKU-MFG-002', '包装膜', '卷', 'PE202612', 40.0000, 0.0000, 26.0000,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00');

-- ---------------------------------------------------------------- 请购与询价

INSERT INTO scm_purchase_requisition (id, tenant_id, requisition_no, title, department_id,
    department_name, applicant, required_date, status, currency, total_amount, remark,
    submitted_by, submitted_at, approved_by, approved_at, reject_reason, created_at, updated_at) VALUES
 ('req_demo_001', 'tnt_demo', 'PR-202612-0001', '十二月钢板与型材补库', 'dept_demo_prd', '生产部',
  '王采购', DATE '2026-12-15', 'APPROVED', 'CNY', 4240.00, '生产计划补库，需在月中前到货',
  'u_demo_buyer', TIMESTAMP '2026-12-03 09:00:00', 'u_demo_manager',
  TIMESTAMP '2026-12-03 15:00:00', NULL,
  TIMESTAMP '2026-12-03 08:30:00', TIMESTAMP '2026-12-03 15:00:00'),
 ('req_demo_002', 'tnt_demo', 'PR-202612-0002', '包装纸箱月度采购', 'dept_demo_log', '物流部',
  '李采购', DATE '2026-12-20', 'PENDING', 'CNY', 1550.00, '等待部门负责人审批',
  'u_demo_buyer', TIMESTAMP '2026-12-10 10:00:00', NULL, NULL, NULL,
  TIMESTAMP '2026-12-10 09:30:00', TIMESTAMP '2026-12-10 10:00:00'),
 ('req_demo_003', 'tnt_demo', 'PR-202612-0003', '行政办公用纸请购', 'dept_demo_adm', '行政部',
  '张行政', DATE '2026-12-28', 'DRAFT', 'CNY', 3450.00, '草稿待完善',
  NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-17 16:00:00', TIMESTAMP '2026-12-17 16:00:00'),
 ('req_second_001', 'tnt_second', 'PR-202612-0001', '注塑件十二月补库', 'dept_second_prd', '生产部',
  '赵采购', DATE '2026-12-18', 'APPROVED', 'CNY', 1650.00, NULL,
  'u_second_buyer', TIMESTAMP '2026-12-04 09:00:00', 'u_second_manager',
  TIMESTAMP '2026-12-04 11:00:00', NULL,
  TIMESTAMP '2026-12-04 08:30:00', TIMESTAMP '2026-12-04 11:00:00');

INSERT INTO scm_purchase_requisition_line (id, tenant_id, requisition_id, line_no, material_id,
    material_code, material_name, spec, unit, quantity, estimated_unit_price, amount, remark,
    created_at, updated_at) VALUES
 ('reql_demo_0011', 'tnt_demo', 'req_demo_001', 1, 'mat_demo_001', 'SKU-RAW-001', '冷轧钢板',
  '1.2mm', '张', 200.0000, 12.3000, 2460.00, NULL,
  TIMESTAMP '2026-12-03 08:30:00', TIMESTAMP '2026-12-03 08:30:00'),
 ('reql_demo_0012', 'tnt_demo', 'req_demo_001', 2, 'mat_demo_002', 'SKU-RAW-002', '铝合金型材',
  '6063', '米', 100.0000, 17.8000, 1780.00, NULL,
  TIMESTAMP '2026-12-03 08:30:00', TIMESTAMP '2026-12-03 08:30:00'),
 ('reql_demo_0021', 'tnt_demo', 'req_demo_002', 1, 'mat_demo_003', 'SKU-PKG-001', '瓦楞纸箱',
  '600x400x300', '个', 500.0000, 3.1000, 1550.00, NULL,
  TIMESTAMP '2026-12-10 09:30:00', TIMESTAMP '2026-12-10 09:30:00'),
 ('reql_demo_0031', 'tnt_demo', 'req_demo_003', 1, 'mat_demo_005', 'SKU-OFF-001', 'A4 复印纸',
  '70g', '箱', 30.0000, 115.0000, 3450.00, NULL,
  TIMESTAMP '2026-12-17 16:00:00', TIMESTAMP '2026-12-17 16:00:00'),
 ('reql_second_0011', 'tnt_second', 'req_second_001', 1, 'mat_second_001', 'SKU-MFG-001',
  '注塑件 A', 'PA66', '个', 300.0000, 5.5000, 1650.00, NULL,
  TIMESTAMP '2026-12-04 08:30:00', TIMESTAMP '2026-12-04 08:30:00');

INSERT INTO scm_purchase_rfq (id, tenant_id, rfq_no, requisition_id, title, status, deadline, buyer,
    awarded_supplier_id, awarded_supplier_name, awarded_quote_id, remark, created_at, updated_at) VALUES
 ('rfq_demo_001', 'tnt_demo', 'RFQ-202612-0001', 'req_demo_001', '十二月钢板与型材询价',
  'EVALUATED', DATE '2026-12-06', '王采购', 'sup_demo_001', '华东精工材料有限公司',
  'quote_demo_001', '两家供应商比价，综合价格与账期选定华东精工',
  TIMESTAMP '2026-12-04 09:00:00', TIMESTAMP '2026-12-05 16:00:00'),
 ('rfq_second_001', 'tnt_second', 'RFQ-202612-0001', 'req_second_001', '注塑件询价',
  'QUOTING', DATE '2026-12-08', '赵采购', NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-05 09:00:00', TIMESTAMP '2026-12-05 09:00:00');

INSERT INTO scm_purchase_quote (id, tenant_id, rfq_id, supplier_id, supplier_name, quote_no,
    lead_days, valid_until, total_amount, selected, status, remark, created_at) VALUES
 ('quote_demo_001', 'tnt_demo', 'rfq_demo_001', 'sup_demo_001', '华东精工材料有限公司',
  'QT-202612-0001', 7, DATE '2026-12-31', 4150.00, TRUE, 'SELECTED', '月结 60 天',
  TIMESTAMP '2026-12-04 14:00:00'),
 ('quote_demo_002', 'tnt_demo', 'rfq_demo_001', 'sup_demo_002', '云启信息技术有限公司',
  'QT-202612-0002', 5, DATE '2026-12-25', 4300.00, FALSE, 'SUBMITTED', '月结 30 天',
  TIMESTAMP '2026-12-04 15:30:00'),
 ('quote_second_001', 'tnt_second', 'rfq_second_001', 'sup_second_001', '制造基地原料供应商',
  'QT-202612-0001', 10, DATE '2026-12-31', 1650.00, FALSE, 'SUBMITTED', NULL,
  TIMESTAMP '2026-12-05 14:00:00');

INSERT INTO scm_purchase_quote_line (id, tenant_id, quote_id, material_id, material_code,
    material_name, unit, quantity, unit_price, amount) VALUES
 ('quotel_demo_0011', 'tnt_demo', 'quote_demo_001', 'mat_demo_001', 'SKU-RAW-001', '冷轧钢板',
  '张', 200.0000, 12.2000, 2440.00),
 ('quotel_demo_0012', 'tnt_demo', 'quote_demo_001', 'mat_demo_002', 'SKU-RAW-002', '铝合金型材',
  '米', 100.0000, 17.1000, 1710.00),
 ('quotel_demo_0021', 'tnt_demo', 'quote_demo_002', 'mat_demo_001', 'SKU-RAW-001', '冷轧钢板',
  '张', 200.0000, 12.6000, 2520.00),
 ('quotel_demo_0022', 'tnt_demo', 'quote_demo_002', 'mat_demo_002', 'SKU-RAW-002', '铝合金型材',
  '米', 100.0000, 17.8000, 1780.00),
 ('quotel_second_0011', 'tnt_second', 'quote_second_001', 'mat_second_001', 'SKU-MFG-001',
  '注塑件 A', '个', 300.0000, 5.5000, 1650.00);

-- ---------------------------------------------------------------- 采购订单

INSERT INTO scm_purchase_order (id, tenant_id, order_no, requisition_id, rfq_id, supplier_id,
    supplier_code, supplier_name, contract_id, order_date, expected_date, status, currency,
    amount_net, tax_amount, total_amount, payment_terms, remark, submitted_by, submitted_at,
    approved_by, approved_at, cancel_reason, created_at, updated_at) VALUES
 ('po_demo_001', 'tnt_demo', 'PO-202612-0001', 'req_demo_001', 'rfq_demo_001', 'sup_demo_001',
  'SUP-2026-0001', '华东精工材料有限公司', 'ctr_demo_001', DATE '2026-12-05', DATE '2026-12-12',
  'PARTIALLY_RECEIVED', 'CNY', 4150.00, 539.50, 4689.50, '月结 60 天',
  '关联合同 ctr_demo_001（仅存合同引用，不跨域写）', 'u_demo_buyer',
  TIMESTAMP '2026-12-05 09:00:00', 'u_demo_manager', TIMESTAMP '2026-12-05 15:00:00', NULL,
  TIMESTAMP '2026-12-05 08:30:00', TIMESTAMP '2026-12-12 10:00:00'),
 ('po_demo_002', 'tnt_demo', 'PO-202612-0002', NULL, NULL, 'sup_demo_003', 'SUP-2026-0003',
  '顺达物流服务有限公司', NULL, DATE '2026-12-08', DATE '2026-12-16', 'APPROVED', 'CNY',
  800.00, 104.00, 904.00, '月结 45 天', '直采订单，无请购', 'u_demo_buyer',
  TIMESTAMP '2026-12-08 09:00:00', 'u_demo_manager', TIMESTAMP '2026-12-08 14:00:00', NULL,
  TIMESTAMP '2026-12-08 08:30:00', TIMESTAMP '2026-12-08 14:00:00'),
 ('po_demo_003', 'tnt_demo', 'PO-202612-0003', NULL, NULL, 'sup_demo_002', 'SUP-2026-0002',
  '云启信息技术有限公司', NULL, DATE '2026-12-02', DATE '2026-12-06', 'PARTIALLY_RECEIVED',
  'CNY', 30000.00, 3900.00, 33900.00, '月结 30 天', '工业交换机采购并退货 2 台',
  'u_demo_buyer', TIMESTAMP '2026-12-02 09:00:00', 'u_demo_manager',
  TIMESTAMP '2026-12-02 11:00:00', NULL,
  TIMESTAMP '2026-12-02 08:30:00', TIMESTAMP '2026-12-06 16:00:00'),
 ('po_second_001', 'tnt_second', 'PO-202612-0001', 'req_second_001', 'rfq_second_001',
  'sup_second_001', 'SUP-2026-0001', '制造基地原料供应商', NULL, DATE '2026-12-06',
  DATE '2026-12-16', 'APPROVED', 'CNY', 1650.00, 214.50, 1864.50, '月结 60 天', NULL,
  'u_second_buyer', TIMESTAMP '2026-12-06 09:00:00', 'u_second_manager',
  TIMESTAMP '2026-12-06 10:00:00', NULL,
  TIMESTAMP '2026-12-06 08:30:00', TIMESTAMP '2026-12-06 10:00:00');

INSERT INTO scm_purchase_order_line (id, tenant_id, order_id, line_no, material_id, material_code,
    material_name, spec, unit, quantity, received_quantity, unit_price, amount, created_at,
    updated_at) VALUES
 ('pol_demo_0011', 'tnt_demo', 'po_demo_001', 1, 'mat_demo_001', 'SKU-RAW-001', '冷轧钢板',
  '1.2mm', '张', 200.0000, 100.0000, 12.2000, 2440.00,
  TIMESTAMP '2026-12-05 08:30:00', TIMESTAMP '2026-12-12 10:00:00'),
 ('pol_demo_0012', 'tnt_demo', 'po_demo_001', 2, 'mat_demo_002', 'SKU-RAW-002', '铝合金型材',
  '6063', '米', 100.0000, 100.0000, 17.1000, 1710.00,
  TIMESTAMP '2026-12-05 08:30:00', TIMESTAMP '2026-12-12 10:00:00'),
 ('pol_demo_0021', 'tnt_demo', 'po_demo_002', 1, 'mat_demo_003', 'SKU-PKG-001', '瓦楞纸箱',
  '600x400x300', '个', 200.0000, 0.0000, 4.0000, 800.00,
  TIMESTAMP '2026-12-08 08:30:00', TIMESTAMP '2026-12-08 08:30:00'),
 ('pol_demo_0031', 'tnt_demo', 'po_demo_003', 1, 'mat_demo_004', 'SKU-IT-001', '工业交换机',
  '24 口', '台', 20.0000, 18.0000, 1500.0000, 30000.00,
  TIMESTAMP '2026-12-02 08:30:00', TIMESTAMP '2026-12-06 16:00:00'),
 ('pol_second_0011', 'tnt_second', 'po_second_001', 1, 'mat_second_001', 'SKU-MFG-001',
  '注塑件 A', 'PA66', '个', 300.0000, 0.0000, 5.5000, 1650.00,
  TIMESTAMP '2026-12-06 08:30:00', TIMESTAMP '2026-12-06 08:30:00');

-- ---------------------------------------------------------------- 收货与退货

INSERT INTO scm_goods_receipt (id, tenant_id, receipt_no, type, status, order_id, order_no,
    supplier_id, supplier_name, warehouse_id, receipt_date, total_amount, operator, remark,
    created_at, confirmed_at) VALUES
 ('gr_demo_001', 'tnt_demo', 'GR-202612-0001', 'RECEIPT', 'CONFIRMED', 'po_demo_001',
  'PO-202612-0001', 'sup_demo_001', '华东精工材料有限公司', 'wh_demo_001', DATE '2026-12-12',
  2930.00, '陈仓', '首批到货验收合格', TIMESTAMP '2026-12-12 09:00:00',
  TIMESTAMP '2026-12-12 10:00:00'),
 ('gr_demo_002', 'tnt_demo', 'GR-202612-0002', 'RECEIPT', 'CONFIRMED', 'po_demo_003',
  'PO-202612-0003', 'sup_demo_002', '云启信息技术有限公司', 'wh_demo_002', DATE '2026-12-06',
  30000.00, '顾储', NULL, TIMESTAMP '2026-12-06 09:00:00', TIMESTAMP '2026-12-06 10:00:00'),
 ('gr_demo_003', 'tnt_demo', 'RT-202612-0001', 'RETURN', 'CONFIRMED', 'po_demo_003',
  'PO-202612-0003', 'sup_demo_002', '云启信息技术有限公司', 'wh_demo_002', DATE '2026-12-06',
  3000.00, '顾储', '到货 2 台端口故障退回', TIMESTAMP '2026-12-06 15:00:00',
  TIMESTAMP '2026-12-06 16:00:00'),
 ('gr_second_001', 'tnt_second', 'GR-202612-0001', 'RECEIPT', 'CONFIRMED', 'po_second_001',
  'PO-202612-0001', 'sup_second_001', '制造基地原料供应商', 'wh_second_001',
  DATE '2026-12-09', 1650.00, '赵仓', NULL, TIMESTAMP '2026-12-09 09:00:00',
  TIMESTAMP '2026-12-09 10:00:00');

INSERT INTO scm_goods_receipt_line (id, tenant_id, receipt_id, order_line_id, material_id,
    material_code, material_name, unit, quantity, unit_price, amount, batch_no, location_id,
    remark, created_at) VALUES
 ('grl_demo_0011', 'tnt_demo', 'gr_demo_001', 'pol_demo_0011', 'mat_demo_001', 'SKU-RAW-001',
  '冷轧钢板', '张', 100.0000, 12.2000, 1220.00, 'B20261201', 'loc_demo_101', NULL,
  TIMESTAMP '2026-12-12 09:00:00'),
 ('grl_demo_0012', 'tnt_demo', 'gr_demo_001', 'pol_demo_0012', 'mat_demo_002', 'SKU-RAW-002',
  '铝合金型材', '米', 100.0000, 17.1000, 1710.00, 'AL202612', 'loc_demo_102', NULL,
  TIMESTAMP '2026-12-12 09:00:00'),
 ('grl_demo_0021', 'tnt_demo', 'gr_demo_002', 'pol_demo_0031', 'mat_demo_004', 'SKU-IT-001',
  '工业交换机', '台', 20.0000, 1500.0000, 30000.00, '', 'loc_demo_201', NULL,
  TIMESTAMP '2026-12-06 09:00:00'),
 ('grl_demo_0031', 'tnt_demo', 'gr_demo_003', 'pol_demo_0031', 'mat_demo_004', 'SKU-IT-001',
  '工业交换机', '台', 2.0000, 1500.0000, 3000.00, '', 'loc_demo_201', '端口故障退货',
  TIMESTAMP '2026-12-06 15:00:00'),
 ('grl_second_0011', 'tnt_second', 'gr_second_001', 'pol_second_0011', 'mat_second_001',
  'SKU-MFG-001', '注塑件 A', '个', 300.0000, 5.5000, 1650.00, 'MFG202612',
  'loc_second_101', NULL, TIMESTAMP '2026-12-09 09:00:00');

-- ---------------------------------------------------------------- 价格库与历史价

INSERT INTO scm_price_library (id, tenant_id, material_id, material_code, material_name, supplier_id,
    supplier_name, price, currency, effective_from, effective_to, source, source_ref, created_at) VALUES
 ('price_demo_001', 'tnt_demo', 'mat_demo_001', 'SKU-RAW-001', '冷轧钢板', 'sup_demo_001',
  '华东精工材料有限公司', 12.2000, 'CNY', DATE '2026-12-04', DATE '2026-12-31', 'RFQ',
  'quote_demo_001', TIMESTAMP '2026-12-04 14:00:00'),
 ('price_demo_002', 'tnt_demo', 'mat_demo_002', 'SKU-RAW-002', '铝合金型材', 'sup_demo_001',
  '华东精工材料有限公司', 17.1000, 'CNY', DATE '2026-12-04', DATE '2026-12-31', 'RFQ',
  'quote_demo_001', TIMESTAMP '2026-12-04 14:00:00'),
 ('price_demo_003', 'tnt_demo', 'mat_demo_003', 'SKU-PKG-001', '瓦楞纸箱', 'sup_demo_003',
  '顺达物流服务有限公司', 4.0000, 'CNY', DATE '2026-12-08', NULL, 'ORDER', 'po_demo_002',
  TIMESTAMP '2026-12-08 14:00:00'),
 ('price_demo_004', 'tnt_demo', 'mat_demo_004', 'SKU-IT-001', '工业交换机', 'sup_demo_002',
  '云启信息技术有限公司', 1500.0000, 'CNY', DATE '2026-12-02', NULL, 'ORDER', 'po_demo_003',
  TIMESTAMP '2026-12-02 11:00:00'),
 ('price_second_001', 'tnt_second', 'mat_second_001', 'SKU-MFG-001', '注塑件 A',
  'sup_second_001', '制造基地原料供应商', 5.5000, 'CNY', DATE '2026-12-05', DATE '2026-12-31',
  'RFQ', 'quote_second_001', TIMESTAMP '2026-12-05 14:00:00');

-- ---------------------------------------------------------------- 库存流水

INSERT INTO scm_stock_movement (id, tenant_id, movement_type, warehouse_id, location_id, material_id,
    material_code, material_name, unit, batch_no, quantity, unit_cost, amount, balance_after,
    source_type, source_ref, operator, occurred_at, remark, created_at) VALUES
 ('mov_demo_001', 'tnt_demo', 'RECEIPT', 'wh_demo_001', 'loc_demo_101', 'mat_demo_001',
  'SKU-RAW-001', '冷轧钢板', '张', 'B20261201', 100.0000, 12.2000, 1220.00, 600.0000,
  'GR', 'gr_demo_001', '陈仓', TIMESTAMP '2026-12-12 10:00:00', '采购收货入库',
  TIMESTAMP '2026-12-12 10:00:00'),
 ('mov_demo_002', 'tnt_demo', 'RECEIPT', 'wh_demo_001', 'loc_demo_102', 'mat_demo_002',
  'SKU-RAW-002', '铝合金型材', '米', 'AL202612', 100.0000, 17.1000, 1710.00, 800.0000,
  'GR', 'gr_demo_001', '陈仓', TIMESTAMP '2026-12-12 10:00:00', '采购收货入库',
  TIMESTAMP '2026-12-12 10:00:00'),
 ('mov_demo_003', 'tnt_demo', 'ISSUE', 'wh_demo_001', 'loc_demo_101', 'mat_demo_001',
  'SKU-RAW-001', '冷轧钢板', '张', 'B20261201', -102.0000, 12.5000, -1275.00, 498.0000,
  'PRODUCTION', 'wo_demo_001', '陈仓', TIMESTAMP '2026-12-16 09:00:00', '生产领用',
  TIMESTAMP '2026-12-16 09:00:00'),
 ('mov_demo_004', 'tnt_demo', 'STOCKTAKE_GAIN', 'wh_demo_001', 'loc_demo_102', 'mat_demo_003',
  'SKU-PKG-001', '瓦楞纸箱', '个', '', 3.0000, 3.2000, 9.60, 1203.0000,
  'STOCKTAKE', 'st_demo_001', '陈仓', TIMESTAMP '2026-12-18 10:00:00', '盘点差异调整',
  TIMESTAMP '2026-12-18 10:00:00'),
 ('mov_demo_005', 'tnt_demo', 'STOCKTAKE_LOSS', 'wh_demo_001', 'loc_demo_101', 'mat_demo_001',
  'SKU-RAW-001', '冷轧钢板', '张', 'B20261201', -2.0000, 12.5000, -25.00, 498.0000,
  'STOCKTAKE', 'st_demo_001', '陈仓', TIMESTAMP '2026-12-18 10:00:00', '盘点差异调整',
  TIMESTAMP '2026-12-18 10:00:00'),
 ('mov_second_001', 'tnt_second', 'RECEIPT', 'wh_second_001', 'loc_second_101',
  'mat_second_001', 'SKU-MFG-001', '注塑件 A', '个', 'MFG202612', 300.0000, 5.5000, 1650.00,
  600.0000, 'GR', 'gr_second_001', '赵仓', TIMESTAMP '2026-12-09 10:00:00', '采购收货入库',
  TIMESTAMP '2026-12-09 10:00:00');

-- ---------------------------------------------------------------- 盘点

INSERT INTO scm_stocktake (id, tenant_id, stocktake_no, warehouse_id, warehouse_name, name, status,
    planned_date, completed_at, adjusted_at, operator, remark, created_at, updated_at) VALUES
 ('st_demo_001', 'tnt_demo', 'ST-202612-0001', 'wh_demo_001', '上海中心仓', '2026 年 12 月上海中心仓盘点',
  'ADJUSTED', DATE '2026-12-18', TIMESTAMP '2026-12-18 09:30:00',
  TIMESTAMP '2026-12-18 10:00:00', '陈仓', '季度循环盘点，差异已调整',
  TIMESTAMP '2026-12-17 17:00:00', TIMESTAMP '2026-12-18 10:00:00'),
 ('st_second_001', 'tnt_second', 'ST-202612-0001', 'wh_second_001', '制造基地仓', '制造基地 12 月盘点',
  'COUNTING', DATE '2026-12-20', NULL, NULL, '赵仓', NULL,
  TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO scm_stocktake_line (id, tenant_id, stocktake_id, material_id, material_code,
    material_name, unit, location_id, location_name, batch_no, book_quantity, counted_quantity,
    difference_quantity, unit_cost, difference_amount, adjusted, remark, created_at, updated_at) VALUES
 ('stl_demo_0011', 'tnt_demo', 'st_demo_001', 'mat_demo_001', 'SKU-RAW-001', '冷轧钢板', '张',
  'loc_demo_101', 'A 区 01 排 01 位', 'B20261201', 500.0000, 498.0000, -2.0000, 12.5000,
  -25.00, TRUE, '边角料损耗', TIMESTAMP '2026-12-17 17:00:00', TIMESTAMP '2026-12-18 10:00:00'),
 ('stl_demo_0012', 'tnt_demo', 'st_demo_001', 'mat_demo_002', 'SKU-RAW-002', '铝合金型材', '米',
  'loc_demo_102', 'A 区 02 排 01 位', 'AL202612', 800.0000, 800.0000, 0.0000, 18.0000,
  0.00, TRUE, NULL, TIMESTAMP '2026-12-17 17:00:00', TIMESTAMP '2026-12-18 10:00:00'),
 ('stl_demo_0013', 'tnt_demo', 'st_demo_001', 'mat_demo_003', 'SKU-PKG-001', '瓦楞纸箱', '个',
  'loc_demo_102', 'A 区 02 排 01 位', '', 1200.0000, 1203.0000, 3.0000, 3.2000,
  9.60, TRUE, '供应商补货多送 3 个', TIMESTAMP '2026-12-17 17:00:00',
  TIMESTAMP '2026-12-18 10:00:00'),
 ('stl_second_0011', 'tnt_second', 'st_second_001', 'mat_second_001', 'SKU-MFG-001', '注塑件 A',
  '个', 'loc_second_101', 'C 区 01 排 01 位', 'MFG202612', 600.0000, 600.0000, 0.0000,
  5.5000, 0.00, FALSE, NULL, TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 09:00:00');

-- ---------------------------------------------------------------- 安全库存预警（种子含两条活跃预警）

INSERT INTO scm_stock_alert (id, tenant_id, material_id, material_code, material_name, warehouse_id,
    warehouse_name, unit, quantity, safety_stock, status, event_id, detected_at, resolved_at,
    last_detected_at, created_at, updated_at) VALUES
 ('alert_demo_001', 'tnt_demo', 'mat_demo_005', 'SKU-OFF-001', 'A4 复印纸', 'wh_demo_002',
  '苏州工厂仓', '箱', 15.0000, 20.0000, 'ACTIVE', NULL, TIMESTAMP '2026-12-18 08:00:00',
  NULL, TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 08:00:00',
  TIMESTAMP '2026-12-18 08:00:00'),
 ('alert_second_001', 'tnt_second', 'mat_second_002', 'SKU-MFG-002', '包装膜', 'wh_second_001',
  '制造基地仓', '卷', 40.0000, 50.0000, 'ACTIVE', NULL, TIMESTAMP '2026-12-18 08:00:00',
  NULL, TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 08:00:00',
  TIMESTAMP '2026-12-18 08:00:00');
