-- 丰麟云资产·固定资产演示种子（租户 tnt_demo）：5 类资产、3 个地点、3 种来源、
-- 20 张资产卡与附属设备、购置与领用时间线、2026 年 1 月折旧样例、1 个在途盘点计划。
-- 另一演示租户 tnt_second 不预置资产，用于跨租户隔离验证。

INSERT INTO eam_asset_category (id, tenant_id, code, name, parent_id, depreciation_method,
                                useful_life_months, residual_rate, expense_account_code,
                                accumulated_account_code, status, sort_order, created_at, updated_at)
VALUES
 ('cat_demo_it', 'tnt_demo', 'AST-IT', '电子设备', NULL, 'STRAIGHT_LINE', 36, 0.0500,
  '660206', '1602', 'ACTIVE', 10, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('cat_demo_mc', 'tnt_demo', 'AST-MC', '机器设备', NULL, 'STRAIGHT_LINE', 120, 0.0500,
  '660206', '1602', 'ACTIVE', 20, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('cat_demo_vh', 'tnt_demo', 'AST-VH', '运输设备', NULL, 'DOUBLE_DECLINING', 48, 0.0500,
  '660206', '1602', 'ACTIVE', 30, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('cat_demo_of', 'tnt_demo', 'AST-OF', '办公家具', NULL, 'STRAIGHT_LINE', 60, 0.0500,
  '660206', '1602', 'ACTIVE', 40, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('cat_demo_bd', 'tnt_demo', 'AST-BD', '房屋建筑物', NULL, 'STRAIGHT_LINE', 240, 0.0500,
  '660206', '1602', 'ACTIVE', 50, TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_location (id, tenant_id, code, name, address, manager, status, created_at, updated_at)
VALUES
 ('loc_demo_hq', 'tnt_demo', 'LOC-HQ', '上海总部 5F', '上海市浦东新区张江路 88 号 5F', '王五',
  'ACTIVE', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('loc_demo_rd', 'tnt_demo', 'LOC-RD', '上海研发中心 3F', '上海市浦东新区张江路 88 号 3F', '赵六',
  'ACTIVE', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('loc_demo_sz', 'tnt_demo', 'LOC-SZ', '深圳分公司 8F', '深圳市南山区科技南路 18 号 8F', '陈十',
  'ACTIVE', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_asset_source (id, tenant_id, code, name, source_type, status, created_at, updated_at)
VALUES
 ('src_demo_purchase', 'tnt_demo', 'SRC-PURCHASE', '采购入账', 'PURCHASE', 'ACTIVE',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('src_demo_construction', 'tnt_demo', 'SRC-CONSTRUCTION', '在建工程转入', 'CONSTRUCTION', 'ACTIVE',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('src_demo_investment', 'tnt_demo', 'SRC-INVESTMENT', '投资者投入', 'INVESTMENT', 'ACTIVE',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_asset (id, tenant_id, asset_no, name, category_id, category_code, category_name,
                       spec, purchase_date, original_cost, residual_rate, useful_life_months,
                       depreciation_method, department_id, department_name, custodian_id,
                       custodian_name, location_id, location_name, source_id, source_name, status,
                       accumulated_depreciation, net_value, depreciated_months,
                       last_depreciation_period, disposed_at, dispose_type, remark,
                       created_at, updated_at)
SELECT a.asset_id, 'tnt_demo', a.asset_no, a.asset_name, c.id, c.code, c.name, a.spec,
       a.purchase_date, a.original_cost, c.residual_rate, c.useful_life_months,
       c.depreciation_method, a.department_id, a.department_name, a.custodian_id,
       a.custodian_name, a.location_id, a.location_name, a.source_id, a.source_name, a.status,
       0.00, a.original_cost, 0, NULL, NULL, NULL, a.remark,
       TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'
FROM (
    SELECT 'ast_demo_001' AS asset_id, 'FL-2026-0001' AS asset_no,
           'ThinkPad X1 Carbon 笔记本' AS asset_name, 'AST-IT' AS category_code,
           '14 英寸 i7/16G/1T' AS spec, DATE '2025-03-15' AS purchase_date,
           12999.00 AS original_cost, 'dept_demo_rd' AS department_id,
           '研发中心' AS department_name, 'u_zhangsan' AS custodian_id, '张三' AS custodian_name,
           'loc_demo_rd' AS location_id, '上海研发中心 3F' AS location_name,
           'src_demo_purchase' AS source_id, '采购入账' AS source_name, 'IN_USE' AS status,
           '研发专用笔记本' AS remark
    UNION ALL SELECT 'ast_demo_002', 'FL-2026-0002', 'MacBook Pro 14', 'AST-IT',
           'M4 Pro/24G/1T', DATE '2025-05-20', 18999.00, 'dept_demo_rd', '研发中心',
           'u_lisi', '李四', 'loc_demo_rd', '上海研发中心 3F',
           'src_demo_purchase', '采购入账', 'IN_USE', '前端构建用机'
    UNION ALL SELECT 'ast_demo_003', 'FL-2026-0003', '戴尔 27 寸显示器', 'AST-IT',
           'U2723QE', DATE '2024-11-08', 3299.00, 'dept_demo_rd', '研发中心',
           'u_zhangsan', '张三', 'loc_demo_rd', '上海研发中心 3F',
           'src_demo_purchase', '采购入账', 'IN_USE', NULL
    UNION ALL SELECT 'ast_demo_004', 'FL-2026-0004', '华为视频会议终端', 'AST-IT',
           'IdeaHub S2 65 英寸', DATE '2024-06-18', 26800.00, 'dept_demo_hq', '集团总部',
           'u_wangwu', '王五', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '总部大会议室'
    UNION ALL SELECT 'ast_demo_005', 'FL-2026-0005', '机房核心交换机', 'AST-IT',
           'S5731-H48T4XC', DATE '2023-09-01', 45600.00, 'dept_demo_rd', '研发中心',
           'u_zhaoliu', '赵六', 'loc_demo_rd', '上海研发中心 3F',
           'src_demo_purchase', '采购入账', 'IN_USE', '双机热备之一'
    UNION ALL SELECT 'ast_demo_006', 'FL-2026-0006', '五轴加工中心', 'AST-MC',
           'VMC-850', DATE '2023-04-10', 860000.00, 'dept_demo_hq', '集团总部',
           'u_sunqi', '孙七', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '一号车间'
    UNION ALL SELECT 'ast_demo_007', 'FL-2026-0007', '注塑机', 'AST-MC',
           'HTF-160X', DATE '2022-12-05', 420000.00, 'dept_demo_hq', '集团总部',
           'u_sunqi', '孙七', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '二号车间'
    UNION ALL SELECT 'ast_demo_008', 'FL-2026-0008', '激光切割机', 'AST-MC',
           'LF3015GA', DATE '2024-02-28', 268000.00, 'dept_demo_hq', '集团总部',
           'u_zhouba', '周八', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IDLE', '待重新排产'
    UNION ALL SELECT 'ast_demo_009', 'FL-2026-0009', '三坐标测量仪', 'AST-MC',
           'Global S 7.10.7', DATE '2024-08-16', 158000.00, 'dept_demo_hq', '集团总部',
           'u_zhouba', '周八', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '质量检验室'
    UNION ALL SELECT 'ast_demo_010', 'FL-2026-0010', '空压机组', 'AST-MC',
           'GA37VSD+', DATE '2021-07-22', 98000.00, 'dept_demo_hq', '集团总部',
           'u_sunqi', '孙七', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '动力站'
    UNION ALL SELECT 'ast_demo_011', 'FL-2026-0011', '高管办公桌', 'AST-OF',
           '1800×900 胡桃木', DATE '2024-03-12', 8400.00, 'dept_demo_hq', '集团总部',
           'u_wangwu', '王五', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '总经理办公室'
    UNION ALL SELECT 'ast_demo_012', 'FL-2026-0012', '会议桌', 'AST-OF',
           '3200×1200', DATE '2024-03-12', 12600.00, 'dept_demo_hq', '集团总部',
           'u_wangwu', '王五', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '5F 大会议室'
    UNION ALL SELECT 'ast_demo_013', 'FL-2026-0013', '人体工学椅', 'AST-OF',
           'Ergo-2 网布', DATE '2025-01-20', 2680.00, 'dept_demo_rd', '研发中心',
           'u_lisi', '李四', 'loc_demo_rd', '上海研发中心 3F',
           'src_demo_purchase', '采购入账', 'IN_USE', NULL
    UNION ALL SELECT 'ast_demo_014', 'FL-2026-0014', '文件柜', 'AST-OF',
           '四门钢制', DATE '2023-10-09', 1800.00, 'dept_demo_hr', '人力资源部',
           'u_zhengjiu', '郑九', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '人事档案柜'
    UNION ALL SELECT 'ast_demo_015', 'FL-2026-0015', '别克 GL8 商务车', 'AST-VH',
           '2024 款 陆尊', DATE '2024-05-06', 329800.00, 'dept_demo_hq', '集团总部',
           'u_wangwu', '王五', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '沪 A·88F88'
    UNION ALL SELECT 'ast_demo_016', 'FL-2026-0016', '比亚迪 汉 EV', 'AST-VH',
           '2023 款 715km', DATE '2023-11-18', 219800.00, 'dept_demo_hq', '集团总部',
           'u_wangwu', '王五', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '沪 A·66E66'
    UNION ALL SELECT 'ast_demo_017', 'FL-2026-0017', '货运厢式车', 'AST-VH',
           '依维柯 4.2 米', DATE '2022-08-30', 158000.00, 'dept_demo_hq', '集团总部',
           'u_sunqi', '孙七', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', '沪 A·55C55'
    UNION ALL SELECT 'ast_demo_018', 'FL-2026-0018', '上海总部 5F 办公用房', 'AST-BD',
           '建筑面积 1200㎡', DATE '2020-12-31', 8600000.00, 'dept_demo_hq', '集团总部',
           'u_wangwu', '王五', 'loc_demo_hq', '上海总部 5F',
           'src_demo_purchase', '采购入账', 'IN_USE', NULL
    UNION ALL SELECT 'ast_demo_019', 'FL-2026-0019', '深圳分公司 8F 办公用房', 'AST-BD',
           '建筑面积 680㎡', DATE '2021-09-15', 5200000.00, 'dept_demo_hq', '集团总部',
           'u_chenshi', '陈十', 'loc_demo_sz', '深圳分公司 8F',
           'src_demo_purchase', '采购入账', 'IN_USE', NULL
    UNION ALL SELECT 'ast_demo_020', 'FL-2026-0020', '研发中心洁净实验室', 'AST-BD',
           '洁净实验室 260㎡', DATE '2024-10-25', 1350000.00, 'dept_demo_rd', '研发中心',
           'u_zhaoliu', '赵六', 'loc_demo_rd', '上海研发中心 3F',
           'src_demo_construction', '在建工程转入', 'IN_USE', '含净化空调与防静电地坪'
) a
JOIN eam_asset_category c ON c.tenant_id = 'tnt_demo' AND c.code = a.category_code;

INSERT INTO eam_asset_accessory (id, tenant_id, asset_id, name, spec, quantity, unit, amount,
                                 remark, created_at, updated_at)
VALUES
 ('acc_demo_001', 'tnt_demo', 'ast_demo_001', '电源适配器', '65W USB-C', 1, '个', 399.00,
  '随机附带', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('acc_demo_002', 'tnt_demo', 'ast_demo_001', '扩展坞', 'Thunderbolt 4', 1, '个', 1299.00,
  '含 HDMI/网口', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('acc_demo_003', 'tnt_demo', 'ast_demo_004', '无线投屏器', 'IdeaShare Key', 2, '个', 1200.00,
  '会议室配套', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('acc_demo_004', 'tnt_demo', 'ast_demo_006', '刀柄套件', 'BT40', 12, '套', 36000.00,
  '随机附件', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_asset_event (id, tenant_id, asset_id, event_type, event_date, from_status,
                             to_status, department_id, department_name, custodian_id,
                             custodian_name, location_id, location_name, counterpart, amount,
                             operator, remark, created_at)
SELECT 'evt_demo_pur_' || a.id, 'tnt_demo', a.id, 'PURCHASE', a.purchase_date, NULL, 'IDLE',
       a.department_id, a.department_name, NULL, NULL, a.location_id, a.location_name,
       a.source_name, a.original_cost, '系统初始化', '购置入账，形成固定资产卡片',
       TIMESTAMP '2026-01-01 00:00:00'
FROM eam_asset a
WHERE a.tenant_id = 'tnt_demo';

INSERT INTO eam_asset_event (id, tenant_id, asset_id, event_type, event_date, from_status,
                             to_status, department_id, department_name, custodian_id,
                             custodian_name, location_id, location_name, counterpart, amount,
                             operator, remark, created_at)
SELECT 'evt_demo_issue_' || a.id, 'tnt_demo', a.id, 'ISSUE', DATE '2026-01-05', 'IDLE', 'IN_USE',
       a.department_id, a.department_name, a.custodian_id, a.custodian_name, a.location_id,
       a.location_name, NULL, NULL, a.custodian_name, '领用交付使用',
       TIMESTAMP '2026-01-05 00:00:00'
FROM eam_asset a
WHERE a.tenant_id = 'tnt_demo' AND a.status = 'IN_USE';

-- 2026 年 1 月折旧样例：3 张直线法资产已计提 1 个月，与明细、批次金额保持一致。
UPDATE eam_asset SET accumulated_depreciation = 343.03, net_value = 12655.97,
       depreciated_months = 1, last_depreciation_period = '2026-01'
WHERE tenant_id = 'tnt_demo' AND id = 'ast_demo_001';
UPDATE eam_asset SET accumulated_depreciation = 680.83, net_value = 859319.17,
       depreciated_months = 1, last_depreciation_period = '2026-01'
WHERE tenant_id = 'tnt_demo' AND id = 'ast_demo_006';
UPDATE eam_asset SET accumulated_depreciation = 133.00, net_value = 8267.00,
       depreciated_months = 1, last_depreciation_period = '2026-01'
WHERE tenant_id = 'tnt_demo' AND id = 'ast_demo_011';

INSERT INTO eam_depreciation_run (id, tenant_id, period_no, run_at, status, asset_count,
                                  total_amount, event_id, operator, remark, created_at, updated_at)
VALUES ('dep_demo_202601', 'tnt_demo', '2026-01', TIMESTAMP '2026-02-01 09:00:00', 'POSTED', 3,
        1156.86, 'evt_demo_dep_202601', '系统初始化', '2026 年 1 月折旧样例',
        TIMESTAMP '2026-02-01 09:00:00', TIMESTAMP '2026-02-01 09:00:00');

INSERT INTO eam_depreciation_detail (id, tenant_id, run_id, asset_id, asset_no, asset_name,
                                     category_code, period_no, method, original_cost, net_before,
                                     amount, accumulated_after, net_after, created_at)
VALUES
 ('depd_demo_001', 'tnt_demo', 'dep_demo_202601', 'ast_demo_001', 'FL-2026-0001',
  'ThinkPad X1 Carbon 笔记本', 'AST-IT', '2026-01', 'STRAIGHT_LINE', 12999.00, 12999.00, 343.03,
  343.03, 12655.97, TIMESTAMP '2026-02-01 09:00:00'),
 ('depd_demo_002', 'tnt_demo', 'dep_demo_202601', 'ast_demo_006', 'FL-2026-0006',
  '五轴加工中心', 'AST-MC', '2026-01', 'STRAIGHT_LINE', 860000.00, 860000.00, 680.83,
  680.83, 859319.17, TIMESTAMP '2026-02-01 09:00:00'),
 ('depd_demo_003', 'tnt_demo', 'dep_demo_202601', 'ast_demo_011', 'FL-2026-0011',
  '高管办公桌', 'AST-OF', '2026-01', 'STRAIGHT_LINE', 8400.00, 8400.00, 133.00,
  133.00, 8267.00, TIMESTAMP '2026-02-01 09:00:00');

INSERT INTO eam_inventory_plan (id, tenant_id, plan_no, name, start_date, end_date,
                                scope_department_id, scope_department_name, owner, status,
                                task_count, checked_count, gain_count, loss_count, closed_at,
                                remark, created_at, updated_at)
VALUES ('inv_demo_2026', 'tnt_demo', 'PD-2026-001', '2026 年度固定资产盘点', DATE '2026-12-01',
        DATE '2026-12-31', 'dept_demo_rd', '研发中心', '赵六', 'IN_PROGRESS', 5, 0, 0, 0, NULL,
        '研发中心先行试点，其余部门 12 月下旬开展',
        TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO eam_inventory_task (id, tenant_id, plan_id, asset_id, asset_no, asset_name,
                                department_name, expected_location_id, expected_location_name,
                                actual_location_id, actual_location_name, result, surplus_name,
                                surplus_spec, surplus_category_id, surplus_original_cost,
                                difference_type, handled, handler, handled_at, remark, checked_at,
                                created_at, updated_at)
SELECT 'invt_demo_' || a.id, 'tnt_demo', 'inv_demo_2026', a.id, a.asset_no, a.name,
       a.department_name, a.location_id, a.location_name, NULL, NULL, 'PENDING', NULL, NULL,
       NULL, NULL, NULL, FALSE, NULL, NULL, NULL, NULL,
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM eam_asset a
WHERE a.tenant_id = 'tnt_demo' AND a.id IN ('ast_demo_001', 'ast_demo_002', 'ast_demo_003',
      'ast_demo_005', 'ast_demo_020');
