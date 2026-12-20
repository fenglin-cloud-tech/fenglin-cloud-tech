-- 制造域演示种子数据（P2 批次一剩余三单元）：
-- MOM-02 班组/工位/派工/报工/条码/WIP/安灯，MOM-03 抽样方案/检验/NCR/8D/追溯/SPC，
-- MOM-04 设备/点检保养/维修/备件/停机/IoT。两个演示租户数据独立，用于跨租户隔离验证。

-- ---------------------------------------------------------------- 单号序列起点

INSERT INTO mom_code_sequence (tenant_id, prefix, next_value) VALUES
 ('tnt_demo', 'DSP', 3),
 ('tnt_demo', 'RPT', 2),
 ('tnt_demo', 'BC', 2),
 ('tnt_demo', 'AND', 2),
 ('tnt_demo', 'SP', 3),
 ('tnt_demo', 'QC', 3),
 ('tnt_demo', 'NCR', 2),
 ('tnt_demo', '8D', 2),
 ('tnt_demo', 'CK', 3),
 ('tnt_demo', 'MT', 2),
 ('tnt_demo', 'CT', 4),
 ('tnt_demo', 'MRO', 2),
 ('tnt_demo', 'SPI', 2),
 ('tnt_second', 'DSP', 1),
 ('tnt_second', 'QC', 1),
 ('tnt_second', 'CK', 1),
 ('tnt_second', 'MRO', 1);

-- ---------------------------------------------------------------- MOM-02 班组 / 工位

INSERT INTO mom_team (id, tenant_id, plant_id, workshop_id, code, name, leader, shift, status,
    created_at, updated_at) VALUES
 ('team_demo_cut', 'tnt_demo', 'plant_demo_001', 'ws_demo_001', 'TM-CUT', '机加班组', '赵强',
  'A', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('team_demo_assy', 'tnt_demo', 'plant_demo_001', 'ws_demo_002', 'TM-ASSY', '总装班组', '孙倩',
  'B', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('team_second_001', 'tnt_second', 'plant_second_001', 'ws_second_001', 'TM-NB01', '宁波总装班组',
  '周涛', 'A', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO mom_workstation (id, tenant_id, plant_id, workshop_id, work_center_id, team_id,
    equipment_id, code, name, status, created_at, updated_at) VALUES
 ('wst_demo_cut_01', 'tnt_demo', 'plant_demo_001', 'ws_demo_001', 'wc_demo_cut', 'team_demo_cut',
  'eq_demo_cut', 'ST-CUT-01', '数控下料工位 1', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wst_demo_assy_01', 'tnt_demo', 'plant_demo_001', 'ws_demo_002', 'wc_demo_assy',
  'team_demo_assy', 'eq_demo_assy', 'ST-ASSY-01', '总装工位 1', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wst_demo_qc_01', 'tnt_demo', 'plant_demo_001', 'ws_demo_002', 'wc_demo_qc', 'team_demo_assy',
  'eq_demo_qc', 'ST-QC-01', '成品检验工位', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('wst_second_001', 'tnt_second', 'plant_second_001', 'ws_second_001', 'wc_second_assy',
  'team_second_001', 'eq_second_001', 'ST-NB-01', '宁波总装工位 1', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

-- ---------------------------------------------------------------- MOM-02 派工 / 报工 / WIP / 条码 / 安灯

INSERT INTO mom_dispatch (id, tenant_id, dispatch_no, order_id, order_no, material_id,
    material_code, material_name, operation_seq, operation_code, operation_name, work_center_id,
    work_center_code, work_center_name, workstation_id, workstation_code, team_id, team_code,
    assigned_to, planned_qty, good_qty, defect_qty, run_minutes_per_unit, status, planned_start,
    planned_end, dispatched_by, dispatched_at, started_at, completed_at, remark, created_at,
    updated_at) VALUES
 ('dsp_demo_001', 'tnt_demo', 'DSP-2026-0001', 'wo_demo_002', 'WO-2026-0001', 'mat_demo_fg',
  'FG-CTRL-CAB', '智能控制柜', 10, 'OP10', '下料', 'wc_demo_cut', 'WC-CUT', '数控下料中心',
  'wst_demo_cut_01', 'ST-CUT-01', 'team_demo_cut', 'TM-CUT', 'u_demo_operator', 50.0000,
  18.0000, 2.0000, 1.50, 'IN_PROGRESS', TIMESTAMP '2026-12-18 08:00:00',
  TIMESTAMP '2026-12-18 12:00:00', 'u_demo_supervisor', TIMESTAMP '2026-12-18 07:50:00',
  TIMESTAMP '2026-12-18 08:00:00', NULL, '试制批下料派工', TIMESTAMP '2026-12-18 07:50:00',
  TIMESTAMP '2026-12-18 10:00:00'),
 ('dsp_demo_002', 'tnt_demo', 'DSP-2026-0002', 'wo_demo_002', 'WO-2026-0001', 'mat_demo_fg',
  'FG-CTRL-CAB', '智能控制柜', 20, 'OP20', '装配', 'wc_demo_assy', 'WC-ASSY', '总装线',
  'wst_demo_assy_01', 'ST-ASSY-01', 'team_demo_assy', 'TM-ASSY', 'u_demo_operator', 20.0000,
  0.0000, 0.0000, 6.00, 'DISPATCHED', TIMESTAMP '2026-12-18 13:00:00',
  TIMESTAMP '2026-12-18 17:00:00', 'u_demo_supervisor', TIMESTAMP '2026-12-18 07:55:00', NULL,
  NULL, '待装配', TIMESTAMP '2026-12-18 07:55:00', TIMESTAMP '2026-12-18 07:55:00');

UPDATE mom_production_order SET status = 'IN_PROGRESS', updated_at = TIMESTAMP '2026-12-18 10:00:00'
WHERE tenant_id = 'tnt_demo' AND id = 'wo_demo_002';

INSERT INTO mom_production_report (id, tenant_id, report_no, dispatch_id, order_id, order_no,
    operation_seq, operation_code, operation_name, workstation_id, team_id, equipment_id,
    batch_no, good_qty, defect_qty, rework_qty, labor_minutes, standard_minutes, shift,
    defect_reason, reported_by, reported_at, remark, created_at) VALUES
 ('rpt_demo_001', 'tnt_demo', 'RPT-2026-0001', 'dsp_demo_001', 'wo_demo_002', 'WO-2026-0001', 10,
  'OP10', '下料', 'wst_demo_cut_01', 'team_demo_cut', 'eq_demo_cut', 'FG-CTRL-CAB-B20261218',
  18.0000, 2.0000, 0.0000, 190.00, 30.00, 'A', '板材毛刺', 'u_demo_operator',
  TIMESTAMP '2026-12-18 10:00:00', '首批下料报工', TIMESTAMP '2026-12-18 10:00:00');

INSERT INTO mom_wip (id, tenant_id, order_id, order_no, operation_seq, operation_code,
    workstation_id, batch_no, input_qty, good_qty, defect_qty, wip_qty, status, updated_at) VALUES
 ('wip_demo_001', 'tnt_demo', 'wo_demo_002', 'WO-2026-0001', 10, 'OP10', 'wst_demo_cut_01',
  'FG-CTRL-CAB-B20261218', 50.0000, 18.0000, 2.0000, 18.0000, 'WIP',
  TIMESTAMP '2026-12-18 10:00:00');

INSERT INTO mom_barcode (id, tenant_id, barcode, barcode_type, order_id, order_no, batch_no,
    operation_seq, material_id, material_code, quantity, status, printed_at, created_at) VALUES
 ('bc_demo_001', 'tnt_demo', 'WO-2026-0001', 'ORDER', 'wo_demo_002', 'WO-2026-0001', NULL, NULL,
  'mat_demo_fg', 'FG-CTRL-CAB', 50.0000, 'ACTIVE', TIMESTAMP '2026-12-18 07:40:00',
  TIMESTAMP '2026-12-18 07:40:00'),
 ('bc_demo_002', 'tnt_demo', 'FG-CTRL-CAB-B20261218', 'BATCH', 'wo_demo_002', 'WO-2026-0001',
  'FG-CTRL-CAB-B20261218', NULL, 'mat_demo_fg', 'FG-CTRL-CAB', 20.0000, 'ACTIVE',
  TIMESTAMP '2026-12-18 07:45:00', TIMESTAMP '2026-12-18 07:45:00'),
 ('bc_demo_003', 'tnt_demo', 'WO-2026-0001-OP10', 'OPERATION', 'wo_demo_002', 'WO-2026-0001',
  'FG-CTRL-CAB-B20261218', 10, 'mat_demo_fg', 'FG-CTRL-CAB', 50.0000, 'ACTIVE',
  TIMESTAMP '2026-12-18 07:50:00', TIMESTAMP '2026-12-18 07:50:00');

INSERT INTO mom_andon_call (id, tenant_id, call_no, order_id, order_no, dispatch_id,
    workstation_id, work_center_id, call_type, call_level, description, status, raised_by,
    raised_at, responded_by, responded_at, resolved_by, resolved_at, resolution, created_at) VALUES
 ('and_demo_001', 'tnt_demo', 'AND-2026-0001', 'wo_demo_002', 'WO-2026-0001', 'dsp_demo_001',
  'wst_demo_cut_01', 'wc_demo_cut', 'QUALITY', 'L2', '首件发现板材毛刺，需工艺确认', 'OPEN',
  'u_demo_operator', TIMESTAMP '2026-12-18 09:30:00', NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-18 09:30:00');

-- ---------------------------------------------------------------- MOM-03 抽样方案 / 检验 / NCR / 8D / 追溯 / SPC

INSERT INTO mom_sampling_plan (id, tenant_id, plan_no, name, inspection_type, lot_size_min,
    lot_size_max, sample_size, aql, accept_qty, reject_qty, status, remark, created_at, updated_at)
VALUES
 ('sp_demo_001', 'tnt_demo', 'SP-2026-0001', '来料常规抽样（AQL 1.0）', 'IQC', 1, 100, 5,
  1.00, 0, 1, 'ACTIVE', '钢板/芯片等原材料来料检验', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('sp_demo_002', 'tnt_demo', 'SP-2026-0002', '出货加严抽样（AQL 0.65）', 'OQC', 101, 500, 20,
  0.65, 0, 1, 'ACTIVE', '整柜出货检验', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('sp_second_001', 'tnt_second', 'SP-2026-0003', '宁波来料抽样', 'IQC', 1, 100, 5, 1.00, 0, 1,
  'ACTIVE', NULL, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO mom_inspection (id, tenant_id, inspection_no, inspection_type, order_id, order_no,
    material_id, material_code, material_name, batch_no, serial_no, sampling_plan_id, lot_qty,
    sample_qty, defect_qty, result, status, inspector, inspected_at, remark, created_at,
    updated_at) VALUES
 ('qc_demo_001', 'tnt_demo', 'QC-2026-0001', 'IQC', NULL, NULL, 'mat_demo_steel', 'RM-STEEL-01',
  '冷轧钢板', 'ST-20261218', NULL, 'sp_demo_001', 120.0000, 5, 0, 'PASS', 'COMPLETED',
  'u_demo_qc', TIMESTAMP '2026-12-18 08:30:00', '钢板来料检验合格', TIMESTAMP '2026-12-18 08:30:00',
  TIMESTAMP '2026-12-18 08:30:00'),
 ('qc_demo_002', 'tnt_demo', 'QC-2026-0002', 'IPQC', 'wo_demo_002', 'WO-2026-0001',
  'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 'FG-CTRL-CAB-B20261218', NULL, 'sp_demo_001',
  20.0000, 5, 2, 'FAIL', 'COMPLETED', 'u_demo_qc', TIMESTAMP '2026-12-18 10:30:00',
  '首件外观毛刺超差', TIMESTAMP '2026-12-18 10:30:00', TIMESTAMP '2026-12-18 10:30:00');

INSERT INTO mom_inspection_item (id, tenant_id, inspection_id, item_no, item_name, item_type,
    standard_value, measured_value, sample_qty, defect_qty, result, remark, created_at) VALUES
 ('qci_demo_001', 'tnt_demo', 'qc_demo_001', 1, '厚度', 'MEASURE', '1.5±0.1mm', '1.52mm', 5, 0,
  'PASS', '千分尺测量', TIMESTAMP '2026-12-18 08:30:00'),
 ('qci_demo_002', 'tnt_demo', 'qc_demo_001', 2, '表面质量', 'VISUAL', '无锈蚀/无划伤', '合格', 5, 0,
  'PASS', '目视检查', TIMESTAMP '2026-12-18 08:30:00'),
 ('qci_demo_003', 'tnt_demo', 'qc_demo_002', 1, '外观', 'VISUAL', '无毛刺', '2 件毛刺',
  5, 2, 'FAIL', '需返修', TIMESTAMP '2026-12-18 10:30:00'),
 ('qci_demo_004', 'tnt_demo', 'qc_demo_002', 2, '柜体尺寸', 'MEASURE', '1200×800×400', '1199×800×400',
  5, 0, 'PASS', NULL, TIMESTAMP '2026-12-18 10:30:00');

INSERT INTO mom_ncr (id, tenant_id, ncr_no, inspection_id, inspection_no, order_id, order_no,
    material_id, material_code, material_name, batch_no, defect_qty, defect_type, defect_desc,
    severity, disposition, status, owner, raised_by, raised_at, disposed_by, disposed_at, closed_at,
    remark, created_at, updated_at) VALUES
 ('ncr_demo_001', 'tnt_demo', 'NCR-2026-0001', 'qc_demo_002', 'QC-2026-0002', 'wo_demo_002',
  'WO-2026-0001', 'mat_demo_fg', 'FG-CTRL-CAB', '智能控制柜', 'FG-CTRL-CAB-B20261218', 2.0000,
  'PROCESS', '下料工序毛刺未清理，超出外观标准', 'MAJOR', NULL, 'OPEN', 'u_demo_qc',
  'u_demo_qc', TIMESTAMP '2026-12-18 10:40:00', NULL, NULL, NULL, '待质量部处置',
  TIMESTAMP '2026-12-18 10:40:00', TIMESTAMP '2026-12-18 10:40:00');

INSERT INTO mom_8d_report (id, tenant_id, report_no, ncr_id, ncr_no, title, team_leader,
    team_members, d1_content, d2_content, d3_content, d4_content, d5_content, d6_content,
    d7_content, d8_content, status, opened_at, closed_at, created_by, created_at, updated_at) VALUES
 ('8d_demo_001', 'tnt_demo', '8D-2026-0001', 'ncr_demo_001', 'NCR-2026-0001', '下料毛刺不良 8D 分析',
  'u_demo_qc', '赵强、孙倩、工艺工程师', 'D1 成立小组：质量、机加、工艺', 'D2 问题描述：2 件柜体边缘毛刺',
  'D3 临时措施：全检并手工去毛刺', 'D4 根因：刀具磨损未按周期更换', NULL, NULL, NULL, NULL,
  'IN_PROGRESS', TIMESTAMP '2026-12-18 11:00:00', NULL, 'u_demo_qc',
  TIMESTAMP '2026-12-18 11:00:00', TIMESTAMP '2026-12-18 11:00:00');

INSERT INTO mom_traceability (id, tenant_id, trace_no, trace_type, ref_no, order_id, order_no,
    material_id, material_code, operation_seq, batch_no, serial_no, parent_ref, event_type,
    quantity, occurred_at, remark, created_at) VALUES
 ('trc_demo_001', 'tnt_demo', 'TRC-RPT-2026-0001', 'BATCH', 'RPT-2026-0001', 'wo_demo_002',
  'WO-2026-0001', 'mat_demo_fg', 'FG-CTRL-CAB', 10, 'FG-CTRL-CAB-B20261218', NULL, NULL,
  'PRODUCE', 18.0000, TIMESTAMP '2026-12-18 10:00:00', '工序 OP10 报工',
  TIMESTAMP '2026-12-18 10:00:00'),
 ('trc_demo_002', 'tnt_demo', 'TRC-QC-2026-0002', 'BATCH', 'QC-2026-0002', 'wo_demo_002',
  'WO-2026-0001', 'mat_demo_fg', 'FG-CTRL-CAB', NULL, 'FG-CTRL-CAB-B20261218', NULL, NULL,
  'INSPECT', 5.0000, TIMESTAMP '2026-12-18 10:30:00', 'IPQC 检验判定 FAIL',
  TIMESTAMP '2026-12-18 10:30:00');

INSERT INTO mom_spc_sample (id, tenant_id, chart_type, item_name, material_code, batch_no,
    subgroup_no, sample_values, sample_size, mean_value, range_value, std_dev, ucl, lcl, cl,
    measured_at, recorded_by, created_at) VALUES
 ('spc_demo_001', 'tnt_demo', 'XBAR_R', '柜体尺寸', 'FG-CTRL-CAB', 'FG-CTRL-CAB-B20261218', 1,
  '1199,1200,1199.5,1200.2,1199.8', 5, 1199.7000, 1.2000, 0.4250, 1200.9750, 1198.4250, 1199.7000,
  TIMESTAMP '2026-12-18 09:00:00', 'u_demo_qc', TIMESTAMP '2026-12-18 09:00:00'),
 ('spc_demo_002', 'tnt_demo', 'XBAR_R', '柜体尺寸', 'FG-CTRL-CAB', 'FG-CTRL-CAB-B20261218', 2,
  '1199.9,1200.1,1199.7,1200.0,1199.8', 5, 1199.9000, 0.4000, 0.1414, 1200.3242, 1199.4758,
  1199.9000, TIMESTAMP '2026-12-18 10:00:00', 'u_demo_qc', TIMESTAMP '2026-12-18 10:00:00'),
 ('spc_demo_003', 'tnt_demo', 'XBAR_R', '柜体尺寸', 'FG-CTRL-CAB', 'FG-CTRL-CAB-B20261218', 3,
  '1200.2,1200.0,1200.1,1199.9,1200.0', 5, 1200.0400, 0.3000, 0.1020, 1200.3460, 1199.7340,
  1200.0400, TIMESTAMP '2026-12-18 11:00:00', 'u_demo_qc', TIMESTAMP '2026-12-18 11:00:00');

-- ---------------------------------------------------------------- MOM-04 设备 / 点检保养 / 维修 / 备件 / 停机 / IoT

INSERT INTO mom_equipment (id, tenant_id, equipment_no, name, eam_asset_id, eam_asset_no,
    equipment_type, model, spec, plant_id, work_center_id, work_center_code, location, status,
    commissioned_date, remark, created_at, updated_at) VALUES
 ('eq_demo_cut', 'tnt_demo', 'EQ-CUT-01', '数控激光切割机', 'ast_demo_008', 'FL-2026-0008',
  'MACHINE', 'HS-G3015', '3000W 光纤激光', 'plant_demo_001', 'wc_demo_cut', 'WC-CUT',
  '上海基地 机加车间 A 区', 'RUNNING', DATE '2024-06-18', '资产信息见 EAM ast_demo_008',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('eq_demo_assy', 'tnt_demo', 'EQ-ASSY-01', '五轴装配加工中心', 'ast_demo_006', 'FL-2026-0006',
  'MACHINE', 'DMU-125', '五轴联动', 'plant_demo_001', 'wc_demo_assy', 'WC-ASSY',
  '上海基地 装配车间 B 区', 'RUNNING', DATE '2023-09-01', '资产信息见 EAM ast_demo_006',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('eq_demo_qc', 'tnt_demo', 'EQ-QC-01', '三坐标测量仪', 'ast_demo_009', 'FL-2026-0009',
  'INSTRUMENT', 'Global S 777', '0.1μm 精度', 'plant_demo_001', 'wc_demo_qc', 'WC-QC',
  '上海基地 检验室', 'RUNNING', DATE '2024-03-15', '资产信息见 EAM ast_demo_009',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('eq_second_001', 'tnt_second', 'EQ-NB-01', '宁波总装线体', 'ast_demo_007', 'FL-2026-0007',
  'MACHINE', 'NB-LINE-01', '泵组总装线', 'plant_second_001', 'wc_second_assy', 'WC-NB-ASSY',
  '宁波基地 总装车间', 'RUNNING', DATE '2024-01-10', '资产信息见 EAM ast_demo_007',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO mom_equipment_check_plan (id, tenant_id, plan_no, equipment_id, equipment_no,
    plan_type, name, cycle_days, standard_minutes, items, next_due_date, assignee, status, remark,
    created_at, updated_at) VALUES
 ('ckp_demo_001', 'tnt_demo', 'CK-2026-0001', 'eq_demo_cut', 'EQ-CUT-01', 'CHECK',
  '激光切割机日点检', 7, 15.00, '冷却水位;镜片清洁;气压;导轨润滑', DATE '2026-12-20',
  'u_demo_maint', 'ACTIVE', '每班点检', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('ckp_demo_002', 'tnt_demo', 'MT-2026-0001', 'eq_demo_cut', 'EQ-CUT-01', 'MAINTENANCE',
  '激光切割机月度保养', 30, 120.00, '更换保护镜片;校准光路;紧固机械件', DATE '2026-12-31',
  'u_demo_maint', 'ACTIVE', '月度计划保养', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('ckp_demo_003', 'tnt_demo', 'CK-2026-0002', 'eq_demo_assy', 'EQ-ASSY-01', 'CHECK',
  '装配中心周点检', 7, 20.00, '主轴温度;润滑压力;夹具定位', DATE '2026-12-22', 'u_demo_maint',
  'ACTIVE', NULL, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('ckp_second_001', 'tnt_second', 'CK-2026-0003', 'eq_second_001', 'EQ-NB-01', 'CHECK',
  '宁波总装线点检', 7, 15.00, '输送带;急停;气路', DATE '2026-12-22', 'u_second_maint', 'ACTIVE',
  NULL, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO mom_equipment_check_task (id, tenant_id, task_no, plan_id, equipment_id, equipment_no,
    plan_type, planned_date, status, result, executor, executed_at, consumed_minutes, remark,
    created_at, updated_at) VALUES
 ('ckt_demo_001', 'tnt_demo', 'CT-2026-0001', 'ckp_demo_001', 'eq_demo_cut', 'EQ-CUT-01', 'CHECK',
  DATE '2026-12-18', 'PENDING', NULL, NULL, NULL, NULL, '待当班点检',
  TIMESTAMP '2026-12-18 07:00:00', TIMESTAMP '2026-12-18 07:00:00'),
 ('ckt_demo_002', 'tnt_demo', 'CT-2026-0002', 'ckp_demo_003', 'eq_demo_assy', 'EQ-ASSY-01', 'CHECK',
  DATE '2026-12-17', 'DONE', 'OK', 'u_demo_maint', TIMESTAMP '2026-12-17 08:20:00', 18.00, '正常',
  TIMESTAMP '2026-12-17 07:00:00', TIMESTAMP '2026-12-17 08:20:00'),
 ('ckt_demo_003', 'tnt_demo', 'CT-2026-0003', 'ckp_demo_002', 'eq_demo_cut', 'EQ-CUT-01',
  'MAINTENANCE', DATE '2026-12-25', 'PENDING', NULL, 'u_demo_maint', NULL, NULL, '月度保养待执行',
  TIMESTAMP '2026-12-18 07:00:00', TIMESTAMP '2026-12-18 07:00:00');

INSERT INTO mom_maintenance_order (id, tenant_id, order_no, equipment_id, equipment_no,
    maintenance_type, priority, fault_desc, status, reported_by, reported_at, assigned_to,
    started_at, completed_at, downtime_minutes, remark, created_at, updated_at) VALUES
 ('mro_demo_001', 'tnt_demo', 'MRO-2026-0001', 'eq_demo_cut', 'EQ-CUT-01', 'REPAIR', 'HIGH',
  '主轴异响并伴随温度升高', 'COMPLETED', 'u_demo_operator', TIMESTAMP '2026-12-17 08:00:00',
  'u_demo_maint', TIMESTAMP '2026-12-17 08:10:00', TIMESTAMP '2026-12-17 10:00:00', 120.00,
  '更换主轴轴承后恢复正常', TIMESTAMP '2026-12-17 08:00:00', TIMESTAMP '2026-12-17 10:00:00');

INSERT INTO mom_spare_part_issue (id, tenant_id, issue_no, maintenance_order_id, equipment_id,
    eam_asset_id, scm_material_id, material_code, material_name, warehouse_id, quantity, unit,
    status, issued_by, issued_at, remark, created_at) VALUES
 ('spi_demo_001', 'tnt_demo', 'SPI-2026-0001', 'mro_demo_001', 'eq_demo_cut', 'ast_demo_008',
  'scm_sp_001', 'SP-BEARING-01', '主轴轴承', 'wh_demo_001', 2.0000, '套', 'ISSUED',
  'u_demo_warehouse', TIMESTAMP '2026-12-17 08:30:00', '备件主数据见 SCM',
  TIMESTAMP '2026-12-17 08:30:00');

INSERT INTO mom_equipment_downtime (id, tenant_id, equipment_id, equipment_no,
    maintenance_order_id, order_id, downtime_type, reason_code, reason, start_at, end_at, minutes,
    recorded_by, recorded_at, remark, created_at) VALUES
 ('dt_demo_001', 'tnt_demo', 'eq_demo_cut', 'EQ-CUT-01', 'mro_demo_001', NULL, 'UNPLANNED',
  'BEARING', '主轴轴承磨损', TIMESTAMP '2026-12-17 08:00:00', TIMESTAMP '2026-12-17 10:00:00',
  120.00, 'u_demo_maint', TIMESTAMP '2026-12-17 10:05:00', '非计划停机', TIMESTAMP '2026-12-17 10:05:00'),
 ('dt_demo_002', 'tnt_demo', 'eq_demo_cut', 'EQ-CUT-01', NULL, NULL, 'PLANNED', 'PM',
  '月度计划保养', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 09:00:00', 60.00,
  'u_demo_maint', TIMESTAMP '2026-12-18 09:05:00', '计划保养停机', TIMESTAMP '2026-12-18 09:05:00');

INSERT INTO mom_iot_reading (id, tenant_id, equipment_id, equipment_no, metric, metric_value,
    unit, quality, source, collected_at, created_at) VALUES
 ('iot_demo_001', 'tnt_demo', 'eq_demo_cut', 'EQ-CUT-01', 'SPINDLE_TEMP', 68.5000, '℃', 'GOOD',
  'edge-gateway-01', TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('iot_demo_002', 'tnt_demo', 'eq_demo_cut', 'EQ-CUT-01', 'VIBRATION', 2.3000, 'mm/s', 'GOOD',
  'edge-gateway-01', TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('iot_demo_003', 'tnt_demo', 'eq_demo_cut', 'EQ-CUT-01', 'OUTPUT_COUNT', 18.0000, '件', 'GOOD',
  'edge-gateway-01', TIMESTAMP '2026-12-18 10:00:00', TIMESTAMP '2026-12-18 10:00:00');
