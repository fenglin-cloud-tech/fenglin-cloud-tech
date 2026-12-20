-- 制造域演示种子数据：工厂/车间/工作中心与日历、物料主数据、2 层 BOM、工艺路线、
-- 主生产计划 MPS、MRP 运行结果（毛需求/净需求/计划订单）、产能负荷与排程、生产工单。
-- 两个演示租户（tnt_demo / tnt_second）数据独立，用于跨租户隔离验证。

-- ---------------------------------------------------------------- 单号序列起点（与下方种子单号衔接）

INSERT INTO mom_code_sequence (tenant_id, prefix, next_value) VALUES
 ('tnt_demo', 'BOM', 5),
 ('tnt_demo', 'RT', 4),
 ('tnt_demo', 'ECN', 2),
 ('tnt_demo', 'MPS', 3),
 ('tnt_demo', 'MRP', 2),
 ('tnt_demo', 'PLO', 6),
 ('tnt_demo', 'APS', 2),
 ('tnt_demo', 'WO', 3),
 ('tnt_second', 'BOM', 5),
 ('tnt_second', 'RT', 4),
 ('tnt_second', 'MPS', 3),
 ('tnt_second', 'WO', 1);

-- ---------------------------------------------------------------- 工厂 / 车间 / 工作中心

INSERT INTO mom_plant (id, tenant_id, code, name, address, manager, status, created_at, updated_at) VALUES
 ('plant_demo_001', 'tnt_demo', 'PLANT-SH', '上海智能制造基地', '上海市嘉定区工业路 88 号', '陈立',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('plant_demo_002', 'tnt_demo', 'PLANT-SZ', '苏州装配基地', '江苏省苏州市工业园区星湖街 66 号', '罗敏',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('plant_second_001', 'tnt_second', 'PLANT-NB', '宁波制造基地', '浙江省宁波市北仑区港城路 18 号', '王海',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO mom_workshop (id, tenant_id, plant_id, plant_code, code, name, manager, status, created_at, updated_at) VALUES
 ('ws_demo_001', 'tnt_demo', 'plant_demo_001', 'PLANT-SH', 'WS-MACH', '机加车间', '赵强',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('ws_demo_002', 'tnt_demo', 'plant_demo_001', 'PLANT-SH', 'WS-ASSY', '装配车间', '孙倩',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('ws_second_001', 'tnt_second', 'plant_second_001', 'PLANT-NB', 'WS-NB01', '总装车间', '周涛',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO mom_work_center (id, tenant_id, plant_id, workshop_id, workshop_code, code, name,
    capacity_minutes_per_day, efficiency, status, created_at, updated_at) VALUES
 ('wc_demo_cut', 'tnt_demo', 'plant_demo_001', 'ws_demo_001', 'WS-MACH', 'WC-CUT', '数控下料中心',
  480.00, 100.00, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wc_demo_assy', 'tnt_demo', 'plant_demo_001', 'ws_demo_002', 'WS-ASSY', 'WC-ASSY', '总装线',
  480.00, 95.00, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wc_demo_qc', 'tnt_demo', 'plant_demo_001', 'ws_demo_002', 'WS-ASSY', 'WC-QC', '成品检验台',
  480.00, 100.00, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wc_second_assy', 'tnt_second', 'plant_second_001', 'ws_second_001', 'WS-NB01', 'WC-NB-ASSY',
  '宁波总装线', 480.00, 100.00, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00');

-- 工作日历：2026-12-21 至 2026-12-31 工作日 480 分钟，周末与元旦休息。
INSERT INTO mom_work_center_calendar (id, tenant_id, work_center_id, calendar_date, available_minutes,
    status, remark, created_at, updated_at) VALUES
 ('cal_cut_1221', 'tnt_demo', 'wc_demo_cut', DATE '2026-12-21', 480.00, 'WORKING', '常规工作日',
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_cut_1222', 'tnt_demo', 'wc_demo_cut', DATE '2026-12-22', 480.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_cut_1223', 'tnt_demo', 'wc_demo_cut', DATE '2026-12-23', 480.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_cut_1224', 'tnt_demo', 'wc_demo_cut', DATE '2026-12-24', 480.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_cut_1225', 'tnt_demo', 'wc_demo_cut', DATE '2026-12-25', 480.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_assy_1221', 'tnt_demo', 'wc_demo_assy', DATE '2026-12-21', 456.00, 'WORKING', '效率 95%',
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_assy_1222', 'tnt_demo', 'wc_demo_assy', DATE '2026-12-22', 456.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_assy_1223', 'tnt_demo', 'wc_demo_assy', DATE '2026-12-23', 456.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_qc_1221', 'tnt_demo', 'wc_demo_qc', DATE '2026-12-21', 480.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('cal_qc_1222', 'tnt_demo', 'wc_demo_qc', DATE '2026-12-22', 480.00, 'WORKING', NULL,
  TIMESTAMP '2026-12-18 00:00:00', TIMESTAMP '2026-12-18 00:00:00');

-- ---------------------------------------------------------------- 物料主数据

INSERT INTO mom_material (id, tenant_id, code, name, spec, unit, category, material_type,
    source_type, scm_material_id, planning_strategy, lead_days, safety_stock, status, created_at,
    updated_at) VALUES
 ('mat_demo_fg', 'tnt_demo', 'FG-CTRL-CAB', '智能控制柜', '1200×800×400', '台', 'FINISHED',
  'MAKE', 'LOCAL', NULL, 'MTS', 1, 0.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_sf', 'tnt_demo', 'SF-CTRL-MOD', '控制模块', 'V2 标准模块', '件', 'SEMI_FINISHED',
  'MAKE', 'LOCAL', NULL, 'MTS', 2, 5.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_steel', 'tnt_demo', 'RM-STEEL-01', '冷轧钢板', '1.5mm', '张', 'RAW',
  'BUY', 'SCM', 'mat_demo_001', 'MTS', 5, 50.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_chip', 'tnt_demo', 'RM-CHIP-01', '主控芯片', 'ARM Cortex-M7', '片', 'RAW',
  'BUY', 'LOCAL', NULL, 'MTS', 7, 200.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_box', 'tnt_demo', 'PK-BOX-01', '出口包装箱', '木箱 1300×900', '个', 'PACKAGING',
  'BUY', 'LOCAL', NULL, 'MTS', 3, 10.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_demo_steel_alt', 'tnt_demo', 'RM-STEEL-02', '冷轧钢板（替代）', '1.8mm', '张', 'RAW',
  'BUY', 'LOCAL', NULL, 'MTS', 6, 30.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_second_fg', 'tnt_second', 'FG-NB-PUMP', '工业泵组', 'NB-200', '台', 'FINISHED',
  'MAKE', 'LOCAL', NULL, 'MTS', 2, 0.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('mat_second_casting', 'tnt_second', 'RM-NB-CAST', '泵体铸件', 'HT250', '件', 'RAW',
  'BUY', 'LOCAL', NULL, 'MTS', 4, 20.0000, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO mom_inventory (id, tenant_id, material_id, material_code, plant_id, warehouse_id,
    on_hand_qty, in_transit_qty, safety_stock, updated_at) VALUES
 ('inv_demo_001', 'tnt_demo', 'mat_demo_steel', 'RM-STEEL-01', 'plant_demo_001', 'wh_demo_001',
  120.0000, 30.0000, 50.0000, TIMESTAMP '2026-12-18 00:00:00'),
 ('inv_demo_002', 'tnt_demo', 'mat_demo_chip', 'RM-CHIP-01', 'plant_demo_001', 'wh_demo_001',
  500.0000, 0.0000, 200.0000, TIMESTAMP '2026-12-18 00:00:00'),
 ('inv_demo_003', 'tnt_demo', 'mat_demo_box', 'PK-BOX-01', 'plant_demo_001', 'wh_demo_001',
  8.0000, 0.0000, 10.0000, TIMESTAMP '2026-12-18 00:00:00'),
 ('inv_demo_004', 'tnt_demo', 'mat_demo_sf', 'SF-CTRL-MOD', 'plant_demo_001', 'wh_demo_001',
  10.0000, 0.0000, 5.0000, TIMESTAMP '2026-12-18 00:00:00'),
 ('inv_second_001', 'tnt_second', 'mat_second_casting', 'RM-NB-CAST', 'plant_second_001', NULL,
  40.0000, 0.0000, 20.0000, TIMESTAMP '2026-12-18 00:00:00');

-- ---------------------------------------------------------------- BOM（2 层 + 替代料草稿版本）

INSERT INTO mom_bom (id, tenant_id, bom_no, material_id, material_code, material_name, version,
    status, base_qty, plant_id, effective_from, effective_to, description, created_by, released_by,
    released_at, created_at, updated_at) VALUES
 ('bom_demo_fg_v1', 'tnt_demo', 'BOM-2026-0001', 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 1,
  'RELEASED', 1.0000, 'plant_demo_001', DATE '2026-01-01', NULL,
  '智能控制柜标准 BOM（第一层）', 'u_demo_planner', 'u_demo_planner',
  TIMESTAMP '2026-12-02 10:00:00', TIMESTAMP '2026-12-01 09:00:00',
  TIMESTAMP '2026-12-02 10:00:00'),
 ('bom_demo_fg_v2', 'tnt_demo', 'BOM-2026-0002', 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 2,
  'DRAFT', 1.0000, 'plant_demo_001', DATE '2027-01-01', NULL,
  '引入替代钢板与用量调整，待 ECN 生效后发布', 'u_demo_planner', NULL, NULL,
  TIMESTAMP '2026-12-15 09:00:00', TIMESTAMP '2026-12-15 09:00:00'),
 ('bom_demo_sf_v1', 'tnt_demo', 'BOM-2026-0003', 'mat_demo_sf', 'SF-CTRL-MOD', '控制模块', 1,
  'RELEASED', 1.0000, 'plant_demo_001', DATE '2026-01-01', NULL,
  '控制模块标准 BOM（第二层）', 'u_demo_planner', 'u_demo_planner',
  TIMESTAMP '2026-12-02 10:10:00', TIMESTAMP '2026-12-01 09:10:00',
  TIMESTAMP '2026-12-02 10:10:00'),
 ('bom_second_fg_v1', 'tnt_second', 'BOM-2026-0004', 'mat_second_fg', 'FG-NB-PUMP',
  '工业泵组', 1, 'RELEASED', 1.0000, 'plant_second_001', DATE '2026-01-01', NULL,
  '宁波基地工业泵组 BOM', 'u_second_planner', 'u_second_planner',
  TIMESTAMP '2026-12-02 11:00:00', TIMESTAMP '2026-12-01 11:00:00',
  TIMESTAMP '2026-12-02 11:00:00');

INSERT INTO mom_bom_line (id, tenant_id, bom_id, line_no, component_material_id, component_code,
    component_name, unit, quantity, loss_rate, substitute_group, substitute_rank, remark, created_at,
    updated_at) VALUES
 ('boml_demo_fg_1', 'tnt_demo', 'bom_demo_fg_v1', 1, 'mat_demo_sf', 'SF-CTRL-MOD', '控制模块',
  '件', 2.0000, 0.00, NULL, 0, '第一层：控制模块 2 件', TIMESTAMP '2026-12-01 09:00:00',
  TIMESTAMP '2026-12-01 09:00:00'),
 ('boml_demo_fg_2', 'tnt_demo', 'bom_demo_fg_v1', 2, 'mat_demo_steel', 'RM-STEEL-01', '冷轧钢板',
  '张', 4.0000, 2.00, 'SG-STEEL', 0, '主料：冷轧钢板 4 张，损耗 2%',
  TIMESTAMP '2026-12-01 09:00:00', TIMESTAMP '2026-12-01 09:00:00'),
 ('boml_demo_fg_3', 'tnt_demo', 'bom_demo_fg_v1', 3, 'mat_demo_box', 'PK-BOX-01', '出口包装箱',
  '个', 1.0000, 0.00, NULL, 0, '包装物', TIMESTAMP '2026-12-01 09:00:00',
  TIMESTAMP '2026-12-01 09:00:00'),
 ('boml_demo_fg_v2_1', 'tnt_demo', 'bom_demo_fg_v2', 1, 'mat_demo_sf', 'SF-CTRL-MOD', '控制模块',
  '件', 2.0000, 0.00, NULL, 0, '第一层：控制模块 2 件', TIMESTAMP '2026-12-15 09:00:00',
  TIMESTAMP '2026-12-15 09:00:00'),
 ('boml_demo_fg_v2_2', 'tnt_demo', 'bom_demo_fg_v2', 2, 'mat_demo_steel', 'RM-STEEL-01', '冷轧钢板',
  '张', 4.5000, 2.00, 'SG-STEEL', 0, '主料：钢板用量上调至 4.5 张',
  TIMESTAMP '2026-12-15 09:00:00', TIMESTAMP '2026-12-15 09:00:00'),
 ('boml_demo_fg_v2_3', 'tnt_demo', 'bom_demo_fg_v2', 3, 'mat_demo_steel_alt', 'RM-STEEL-02',
  '冷轧钢板（替代）', '张', 4.5000, 2.00, 'SG-STEEL', 1, '替代料：1.8mm 钢板可替代',
  TIMESTAMP '2026-12-15 09:00:00', TIMESTAMP '2026-12-15 09:00:00'),
 ('boml_demo_sf_1', 'tnt_demo', 'bom_demo_sf_v1', 1, 'mat_demo_chip', 'RM-CHIP-01', '主控芯片',
  '片', 8.0000, 0.00, NULL, 0, '第二层：主控芯片 8 片', TIMESTAMP '2026-12-01 09:10:00',
  TIMESTAMP '2026-12-01 09:10:00'),
 ('boml_demo_sf_2', 'tnt_demo', 'bom_demo_sf_v1', 2, 'mat_demo_box', 'PK-BOX-01', '出口包装箱',
  '个', 1.0000, 0.00, NULL, 0, '模块内包装', TIMESTAMP '2026-12-01 09:10:00',
  TIMESTAMP '2026-12-01 09:10:00'),
 ('boml_second_fg_1', 'tnt_second', 'bom_second_fg_v1', 1, 'mat_second_casting', 'RM-NB-CAST',
  '泵体铸件', '件', 1.0000, 0.00, NULL, 0, '宁波基地泵体铸件', TIMESTAMP '2026-12-01 11:00:00',
  TIMESTAMP '2026-12-01 11:00:00');

-- ---------------------------------------------------------------- 工艺路线与工序参数

INSERT INTO mom_routing (id, tenant_id, routing_no, material_id, material_code, material_name,
    version, status, plant_id, effective_from, effective_to, description, created_by, released_by,
    released_at, created_at, updated_at) VALUES
 ('rt_demo_fg_v1', 'tnt_demo', 'RT-2026-0001', 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 1,
  'RELEASED', 'plant_demo_001', DATE '2026-01-01', NULL, '控制柜标准工艺：下料 → 装配 → 检验',
  'u_demo_planner', 'u_demo_planner', TIMESTAMP '2026-12-02 10:20:00',
  TIMESTAMP '2026-12-01 10:00:00', TIMESTAMP '2026-12-02 10:20:00'),
 ('rt_demo_sf_v1', 'tnt_demo', 'RT-2026-0002', 'mat_demo_sf', 'SF-CTRL-MOD', '控制模块', 1,
  'RELEASED', 'plant_demo_001', DATE '2026-01-01', NULL, '控制模块工艺：贴片 → 组装',
  'u_demo_planner', 'u_demo_planner', TIMESTAMP '2026-12-02 10:30:00',
  TIMESTAMP '2026-12-01 10:10:00', TIMESTAMP '2026-12-02 10:30:00'),
 ('rt_second_fg_v1', 'tnt_second', 'RT-2026-0003', 'mat_second_fg', 'FG-NB-PUMP', '工业泵组', 1,
  'RELEASED', 'plant_second_001', DATE '2026-01-01', NULL, '宁波基地泵组总装工艺',
  'u_second_planner', 'u_second_planner', TIMESTAMP '2026-12-02 11:10:00',
  TIMESTAMP '2026-12-01 11:10:00', TIMESTAMP '2026-12-02 11:10:00');

INSERT INTO mom_routing_operation (id, tenant_id, routing_id, seq_no, operation_code, name,
    work_center_id, work_center_code, work_center_name, setup_minutes, run_minutes_per_unit,
    queue_minutes, description, created_at, updated_at) VALUES
 ('op_demo_fg_10', 'tnt_demo', 'rt_demo_fg_v1', 10, 'OP10', '下料', 'wc_demo_cut', 'WC-CUT',
  '数控下料中心', 30.00, 1.50, 10.00, '钢板下料与折弯', TIMESTAMP '2026-12-01 10:00:00',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('op_demo_fg_20', 'tnt_demo', 'rt_demo_fg_v1', 20, 'OP20', '装配', 'wc_demo_assy', 'WC-ASSY',
  '总装线', 20.00, 6.00, 5.00, '柜体与模块总装', TIMESTAMP '2026-12-01 10:00:00',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('op_demo_fg_30', 'tnt_demo', 'rt_demo_fg_v1', 30, 'OP30', '检验', 'wc_demo_qc', 'WC-QC',
  '成品检验台', 5.00, 0.50, 0.00, '通电与安规检验', TIMESTAMP '2026-12-01 10:00:00',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('op_demo_sf_10', 'tnt_demo', 'rt_demo_sf_v1', 10, 'OP10', '贴片', 'wc_demo_cut', 'WC-CUT',
  '数控下料中心', 20.00, 0.80, 5.00, '主控芯片贴片', TIMESTAMP '2026-12-01 10:10:00',
  TIMESTAMP '2026-12-01 10:10:00'),
 ('op_demo_sf_20', 'tnt_demo', 'rt_demo_sf_v1', 20, 'OP20', '组装', 'wc_demo_assy', 'WC-ASSY',
  '总装线', 10.00, 2.50, 5.00, '模块组装与烧录', TIMESTAMP '2026-12-01 10:10:00',
  TIMESTAMP '2026-12-01 10:10:00'),
 ('op_second_fg_10', 'tnt_second', 'rt_second_fg_v1', 10, 'OP10', '总装', 'wc_second_assy',
  'WC-NB-ASSY', '宁波总装线', 15.00, 3.00, 5.00, '泵组总装', TIMESTAMP '2026-12-01 11:10:00',
  TIMESTAMP '2026-12-01 11:10:00');

INSERT INTO mom_operation_parameter (id, tenant_id, operation_id, param_key, param_value, unit,
    remark, created_at) VALUES
 ('param_demo_001', 'tnt_demo', 'op_demo_fg_10', 'CUTTING_SPEED', '1200', 'mm/min', '下料速度',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('param_demo_002', 'tnt_demo', 'op_demo_fg_10', 'TOLERANCE', '±0.2', 'mm', '尺寸公差',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('param_demo_003', 'tnt_demo', 'op_demo_fg_20', 'TORQUE', '12', 'N·m', '装配扭矩',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('param_demo_004', 'tnt_demo', 'op_demo_fg_30', 'VOLTAGE_TEST', '220V/60s', NULL, '耐压测试',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('param_demo_005', 'tnt_demo', 'op_demo_sf_10', 'SOLDER_TEMP', '245', '℃', '回流焊温度',
  TIMESTAMP '2026-12-01 10:10:00');

-- ---------------------------------------------------------------- 设计变更 ECN

INSERT INTO mom_ecn (id, tenant_id, ecn_no, title, change_reason, change_type, material_id,
    material_code, material_name, target_bom_id, target_routing_id, status, effective_date,
    submitted_by, submitted_at, approved_by, approved_at, reject_reason, effective_at, created_by,
    created_at, updated_at) VALUES
 ('ecn_demo_001', 'tnt_demo', 'ECN-2026-0001', '控制柜钢板用量上调并引入替代料',
  '供应商钢板厚度规格调整，需上调单台用量并登记替代料', 'BOM', 'mat_demo_fg', 'FG-CTRL-CAB',
  '智能控制柜', 'bom_demo_fg_v2', NULL, 'DRAFT', DATE '2027-01-01',
  NULL, NULL, NULL, NULL, NULL, NULL, 'u_demo_planner',
  TIMESTAMP '2026-12-15 09:30:00', TIMESTAMP '2026-12-15 09:30:00');

INSERT INTO mom_ecn_line (id, tenant_id, ecn_id, line_no, change_action, bom_line_id,
    component_material_id, component_code, component_name, unit, quantity, loss_rate,
    substitute_group, substitute_rank, remark, created_at) VALUES
 ('ecnl_demo_001', 'tnt_demo', 'ecn_demo_001', 1, 'UPDATE', 'boml_demo_fg_v2_2', 'mat_demo_steel',
  'RM-STEEL-01', '冷轧钢板', '张', 5.0000, 2.00, 'SG-STEEL', 0, '用量由 4.5 张上调至 5 张',
  TIMESTAMP '2026-12-15 09:30:00');

-- ---------------------------------------------------------------- 主生产计划与 MRP 结果

INSERT INTO mom_mps (id, tenant_id, mps_no, name, plant_id, period, status, remark, created_by,
    released_by, released_at, created_at, updated_at) VALUES
 ('mps_demo_001', 'tnt_demo', 'MPS-2026-0001', '2026 年 12 月控制柜主生产计划', 'plant_demo_001',
  '2026-12', 'RELEASED', '含成品与半成品独立需求', 'u_demo_planner', 'u_demo_planner',
  TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-17 16:00:00',
  TIMESTAMP '2026-12-18 08:00:00'),
 ('mps_second_001', 'tnt_second', 'MPS-2026-0002', '宁波基地 12 月泵组计划', 'plant_second_001',
  '2026-12', 'DRAFT', '待计划评审', 'u_second_planner', NULL, NULL,
  TIMESTAMP '2026-12-17 16:00:00', TIMESTAMP '2026-12-17 16:00:00');

INSERT INTO mom_mps_line (id, tenant_id, mps_id, line_no, material_id, material_code, material_name,
    unit, demand_date, quantity, priority, status, remark) VALUES
 ('mpsl_demo_001', 'tnt_demo', 'mps_demo_001', 1, 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜',
  '台', DATE '2026-12-28', 100.0000, 1, 'PLANNED', '客户订单独立需求'),
 ('mpsl_demo_002', 'tnt_demo', 'mps_demo_001', 2, 'mat_demo_sf', 'SF-CTRL-MOD', '控制模块',
  '件', DATE '2026-12-25', 20.0000, 2, 'PLANNED', '备件独立需求'),
 ('mpsl_second_001', 'tnt_second', 'mps_second_001', 1, 'mat_second_fg', 'FG-NB-PUMP', '工业泵组',
  '台', DATE '2026-12-29', 30.0000, 1, 'PLANNED', '宁波基地独立需求');

INSERT INTO mom_mrp_run (id, tenant_id, run_no, mps_id, plant_id, status, run_at, run_by,
    demand_count, planned_order_count, remark) VALUES
 ('mrp_demo_001', 'tnt_demo', 'MRP-2026-0001', 'mps_demo_001', 'plant_demo_001', 'COMPLETED',
  TIMESTAMP '2026-12-18 08:30:00', 'u_demo_planner', 5, 5, '12 月计划 MRP 运行结果（低层码逐层展开）');

INSERT INTO mom_mrp_demand (id, tenant_id, run_id, level, material_id, material_code,
    material_name, unit, gross_requirement, on_hand_qty, in_transit_qty, safety_stock,
    net_requirement, planned_order_qty, planned_start_date, planned_release_date, source_type,
    parent_material_code, bom_id, created_at) VALUES
 ('mrpd_demo_001', 'tnt_demo', 'mrp_demo_001', 0, 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', '台',
  100.0000, 0.0000, 0.0000, 0.0000, 100.0000, 100.0000, DATE '2026-12-27', DATE '2026-12-27',
  'MPS', NULL, NULL, TIMESTAMP '2026-12-18 08:30:00'),
 ('mrpd_demo_002', 'tnt_demo', 'mrp_demo_001', 1, 'mat_demo_sf', 'SF-CTRL-MOD', '控制模块', '件',
  220.0000, 10.0000, 0.0000, 5.0000, 215.0000, 215.0000, DATE '2026-12-26', DATE '2026-12-26',
  'BOM', 'FG-CTRL-CAB', 'bom_demo_fg_v1', TIMESTAMP '2026-12-18 08:30:00'),
 ('mrpd_demo_003', 'tnt_demo', 'mrp_demo_001', 1, 'mat_demo_steel', 'RM-STEEL-01', '冷轧钢板', '张',
  408.0000, 120.0000, 30.0000, 50.0000, 308.0000, 308.0000, DATE '2026-12-23', DATE '2026-12-23',
  'BOM', 'FG-CTRL-CAB', 'bom_demo_fg_v1', TIMESTAMP '2026-12-18 08:30:00'),
 ('mrpd_demo_004', 'tnt_demo', 'mrp_demo_001', 2, 'mat_demo_chip', 'RM-CHIP-01', '主控芯片', '片',
  1720.0000, 500.0000, 0.0000, 200.0000, 1420.0000, 1420.0000, DATE '2026-12-21',
  DATE '2026-12-21', 'BOM', 'SF-CTRL-MOD', 'bom_demo_sf_v1', TIMESTAMP '2026-12-18 08:30:00'),
 ('mrpd_demo_005', 'tnt_demo', 'mrp_demo_001', 2, 'mat_demo_box', 'PK-BOX-01', '出口包装箱', '个',
  215.0000, 8.0000, 0.0000, 10.0000, 217.0000, 217.0000, DATE '2026-12-25', DATE '2026-12-25',
  'BOM', 'SF-CTRL-MOD', 'bom_demo_sf_v1', TIMESTAMP '2026-12-18 08:30:00');

INSERT INTO mom_planned_order (id, tenant_id, run_id, order_no, material_id, material_code,
    material_name, unit, order_type, quantity, start_date, due_date, status, source_type,
    source_ref, created_at) VALUES
 ('plo_demo_001', 'tnt_demo', 'mrp_demo_001', 'PLO-2026-0001', 'mat_demo_fg', 'FG-CTRL-CAB',
  '智能控制柜', '台', 'MAKE', 100.0000, DATE '2026-12-27', DATE '2026-12-28', 'PLANNED', 'MPS',
  'mps_demo_001', TIMESTAMP '2026-12-18 08:30:00'),
 ('plo_demo_002', 'tnt_demo', 'mrp_demo_001', 'PLO-2026-0002', 'mat_demo_sf', 'SF-CTRL-MOD',
  '控制模块', '件', 'MAKE', 215.0000, DATE '2026-12-26', DATE '2026-12-28', 'PLANNED', 'BOM',
  'mps_demo_001', TIMESTAMP '2026-12-18 08:30:00'),
 ('plo_demo_003', 'tnt_demo', 'mrp_demo_001', 'PLO-2026-0003', 'mat_demo_steel', 'RM-STEEL-01',
  '冷轧钢板', '张', 'BUY', 308.0000, DATE '2026-12-23', DATE '2026-12-28', 'PLANNED', 'BOM',
  'mps_demo_001', TIMESTAMP '2026-12-18 08:30:00'),
 ('plo_demo_004', 'tnt_demo', 'mrp_demo_001', 'PLO-2026-0004', 'mat_demo_chip', 'RM-CHIP-01',
  '主控芯片', '片', 'BUY', 1420.0000, DATE '2026-12-21', DATE '2026-12-28', 'PLANNED', 'BOM',
  'mps_demo_001', TIMESTAMP '2026-12-18 08:30:00'),
 ('plo_demo_005', 'tnt_demo', 'mrp_demo_001', 'PLO-2026-0005', 'mat_demo_box', 'PK-BOX-01',
  '出口包装箱', '个', 'BUY', 217.0000, DATE '2026-12-25', DATE '2026-12-28', 'PLANNED', 'BOM',
  'mps_demo_001', TIMESTAMP '2026-12-18 08:30:00');

-- ---------------------------------------------------------------- 产能负荷与 APS 排程

INSERT INTO mom_capacity_load (id, tenant_id, plant_id, work_center_id, work_center_code,
    work_center_name, load_date, required_minutes, available_minutes, load_rate, source_type,
    source_ref, created_at) VALUES
 ('load_demo_001', 'tnt_demo', 'plant_demo_001', 'wc_demo_cut', 'WC-CUT', '数控下料中心',
  DATE '2026-12-21', 190.00, 480.00, 39.58, 'MRP', 'mrp_demo_001',
  TIMESTAMP '2026-12-18 08:40:00'),
 ('load_demo_002', 'tnt_demo', 'plant_demo_001', 'wc_demo_assy', 'WC-ASSY', '总装线',
  DATE '2026-12-21', 456.00, 456.00, 100.00, 'MRP', 'mrp_demo_001',
  TIMESTAMP '2026-12-18 08:40:00'),
 ('load_demo_003', 'tnt_demo', 'plant_demo_001', 'wc_demo_assy', 'WC-ASSY', '总装线',
  DATE '2026-12-22', 145.00, 456.00, 31.80, 'MRP', 'mrp_demo_001',
  TIMESTAMP '2026-12-18 08:40:00'),
 ('load_demo_004', 'tnt_demo', 'plant_demo_001', 'wc_demo_qc', 'WC-QC', '成品检验台',
  DATE '2026-12-22', 55.00, 480.00, 11.46, 'MRP', 'mrp_demo_001',
  TIMESTAMP '2026-12-18 08:40:00');

INSERT INTO mom_schedule (id, tenant_id, schedule_no, plant_id, order_id, order_no, material_id,
    material_code, material_name, operation_seq, operation_code, operation_name, work_center_id,
    work_center_code, work_center_name, planned_start, planned_end, required_minutes, priority,
    status, created_at) VALUES
 ('sch_demo_001', 'tnt_demo', 'APS-2026-0001', 'plant_demo_001', 'wo_demo_002', 'WO-2026-0001',
  'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 10, 'OP10', '下料', 'wc_demo_cut', 'WC-CUT',
  '数控下料中心', TIMESTAMP '2026-12-21 08:00:00', TIMESTAMP '2026-12-21 11:10:00', 190.00, 1,
  'PLANNED', TIMESTAMP '2026-12-18 08:50:00'),
 ('sch_demo_002', 'tnt_demo', 'APS-2026-0001', 'plant_demo_001', 'wo_demo_002', 'WO-2026-0001',
  'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 20, 'OP20', '装配', 'wc_demo_assy', 'WC-ASSY',
  '总装线', TIMESTAMP '2026-12-21 11:10:00', TIMESTAMP '2026-12-21 16:30:00', 325.00, 1,
  'PLANNED', TIMESTAMP '2026-12-18 08:50:00'),
 ('sch_demo_003', 'tnt_demo', 'APS-2026-0001', 'plant_demo_001', 'wo_demo_002', 'WO-2026-0001',
  'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 30, 'OP30', '检验', 'wc_demo_qc', 'WC-QC',
  '成品检验台', TIMESTAMP '2026-12-21 16:30:00', TIMESTAMP '2026-12-21 16:55:00', 30.00, 1,
  'PLANNED', TIMESTAMP '2026-12-18 08:50:00');

-- ---------------------------------------------------------------- 生产工单（头/行）

INSERT INTO mom_production_order (id, tenant_id, order_no, material_id, material_code,
    material_name, unit, plant_id, quantity, status, planned_start_date, planned_end_date,
    source_type, source_ref, mps_id, mrp_run_id, planned_order_id, released_by, released_at,
    closed_at, remark, created_at, updated_at) VALUES
 ('wo_demo_001', 'tnt_demo', 'WO-2026-0002', 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', '台',
  'plant_demo_001', 100.0000, 'DRAFT', DATE '2026-12-27', DATE '2026-12-28', 'MRP', 'mrp_demo_001',
  'mps_demo_001', 'mrp_demo_001', 'plo_demo_001', NULL, NULL, NULL, '由计划订单 PLO-2026-0001 转入，待下达',
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('wo_demo_002', 'tnt_demo', 'WO-2026-0001', 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', '台',
  'plant_demo_001', 50.0000, 'RELEASED', DATE '2026-12-21', DATE '2026-12-22', 'MANUAL', NULL,
  NULL, NULL, NULL, 'u_demo_planner', TIMESTAMP '2026-12-18 09:10:00', NULL,
  '试制批工单，已下达', TIMESTAMP '2026-12-18 09:05:00', TIMESTAMP '2026-12-18 09:10:00');

INSERT INTO mom_production_order_line (id, tenant_id, order_id, line_no, line_type, material_id,
    material_code, material_name, unit, required_qty, issued_qty, operation_seq, remark) VALUES
 ('wol_demo_001', 'tnt_demo', 'wo_demo_001', 1, 'PRODUCT', 'mat_demo_fg', 'FG-CTRL-CAB',
  '智能控制柜', '台', 100.0000, 0.0000, NULL, '产出品'),
 ('wol_demo_002', 'tnt_demo', 'wo_demo_001', 2, 'COMPONENT', 'mat_demo_sf', 'SF-CTRL-MOD',
  '控制模块', '件', 200.0000, 0.0000, NULL, '替代组 SG-STEEL'),
 ('wol_demo_003', 'tnt_demo', 'wo_demo_001', 3, 'COMPONENT', 'mat_demo_steel', 'RM-STEEL-01',
  '冷轧钢板', '张', 408.0000, 0.0000, NULL, '替代组 SG-STEEL'),
 ('wol_demo_004', 'tnt_demo', 'wo_demo_001', 4, 'COMPONENT', 'mat_demo_box', 'PK-BOX-01',
  '出口包装箱', '个', 100.0000, 0.0000, NULL, NULL),
 ('wol_demo_005', 'tnt_demo', 'wo_demo_002', 1, 'PRODUCT', 'mat_demo_fg', 'FG-CTRL-CAB',
  '智能控制柜', '台', 50.0000, 0.0000, NULL, '产出品'),
 ('wol_demo_006', 'tnt_demo', 'wo_demo_002', 2, 'COMPONENT', 'mat_demo_sf', 'SF-CTRL-MOD',
  '控制模块', '件', 100.0000, 0.0000, NULL, '替代组 SG-STEEL'),
 ('wol_demo_007', 'tnt_demo', 'wo_demo_002', 3, 'COMPONENT', 'mat_demo_steel', 'RM-STEEL-01',
  '冷轧钢板', '张', 204.0000, 0.0000, NULL, '替代组 SG-STEEL');
