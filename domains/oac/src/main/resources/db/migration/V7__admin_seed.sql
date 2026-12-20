-- 协同办公行政服务（FL-OAC-03）演示种子：覆盖用车申请/派车/归还、访客与门禁、
-- 办公用品领用与出库、食堂订餐与餐补、宿舍分配、行政费用与报销归集、
-- 行政服务目录与工单；另为 tnt_second 准备少量数据用于跨租户隔离验证。

INSERT INTO oac_admin_vehicle (id, tenant_id, plate_no, model, seats, status, remark,
                               created_at, updated_at) VALUES
 ('veh_demo_001', 'tnt_demo', '沪A·FL001', '别克 GL8', 7, 'AVAILABLE', '行政接待用车',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('veh_demo_002', 'tnt_demo', '沪A·FL002', '丰田 考斯特', 19, 'IN_USE', '通勤班车',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('veh_demo_003', 'tnt_demo', '沪A·FL003', '大众 帕萨特', 5, 'MAINTENANCE', '年度保养',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-17 00:00:00'),
 ('veh_second_001', 'tnt_second', '苏E·MF001', '江铃 全顺', 9, 'AVAILABLE', '制造基地用车',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO oac_admin_driver (id, tenant_id, name, phone, license_no, license_type, status,
                              created_at, updated_at) VALUES
 ('drv_demo_001', 'tnt_demo', '王建国', '13800001001', 'DL-310000-0001', 'A1', 'AVAILABLE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('drv_demo_002', 'tnt_demo', '李海峰', '13800001002', 'DL-310000-0002', 'B1', 'ON_TRIP',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-18 00:00:00'),
 ('drv_demo_003', 'tnt_demo', '赵志强', '13800001003', 'DL-310000-0003', 'C1', 'LEAVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-16 00:00:00'),
 ('drv_second_001', 'tnt_second', '孙师傅', '13800002001', 'DL-320000-0001', 'A2', 'AVAILABLE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO oac_admin_vehicle_request (id, tenant_id, request_no, applicant_id, applicant_name,
    department_id, purpose, origin, destination, passenger_count, start_time, end_time, status,
    approver_id, approver_name, approved_at, reject_reason, vehicle_id, vehicle_plate, driver_id,
    driver_name, start_mileage, end_mileage, distance, dispatched_at, returned_at, created_at,
    updated_at) VALUES
 ('vr_demo_001', 'tnt_demo', 'VR-2026-0001', 'u_zhangsan', '张三', 'dept_demo_rd',
  '客户现场方案汇报', '公司总部', '浦东客户现场', 3,
  TIMESTAMP '2026-12-22 09:00:00', TIMESTAMP '2026-12-22 12:00:00', 'PENDING',
  NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('vr_demo_002', 'tnt_demo', 'VR-2026-0002', 'u_tadmin', '租户管理员', NULL,
  '年度经营分析会接送', '公司总部', '虹桥机场', 4,
  TIMESTAMP '2026-12-20 08:00:00', TIMESTAMP '2026-12-20 11:00:00', 'DISPATCHED',
  'u_tadmin', '租户管理员', TIMESTAMP '2026-12-18 10:00:00', NULL, 'veh_demo_002',
  '沪A·FL002', 'drv_demo_002', '李海峰', 32000.0, NULL, NULL,
  TIMESTAMP '2026-12-18 10:30:00', NULL, TIMESTAMP '2026-12-17 15:00:00',
  TIMESTAMP '2026-12-18 10:30:00'),
 ('vr_demo_003', 'tnt_demo', 'VR-2026-0003', 'u_zhangsan', '张三', 'dept_demo_rd',
  '供应商走访', '公司总部', '苏州工业园区', 2,
  TIMESTAMP '2026-12-17 08:30:00', TIMESTAMP '2026-12-17 18:00:00', 'RETURNED',
  'u_tadmin', '租户管理员', TIMESTAMP '2026-12-15 09:00:00', NULL, 'veh_demo_001',
  '沪A·FL001', 'drv_demo_001', '王建国', 12000.0, 12160.5, 160.5,
  TIMESTAMP '2026-12-16 18:00:00', TIMESTAMP '2026-12-17 18:30:00',
  TIMESTAMP '2026-12-14 10:00:00', TIMESTAMP '2026-12-17 18:30:00'),
 ('vr_second_001', 'tnt_second', 'VR-2026-1001', 'u_lisi', '李四', 'dept_second_prod',
  '设备备件提货', '制造基地', '供应商仓库', 2,
  TIMESTAMP '2026-12-21 09:00:00', TIMESTAMP '2026-12-21 12:00:00', 'PENDING',
  NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO oac_admin_visitor (id, tenant_id, visit_no, visitor_name, company, phone, host_id,
    host_name, purpose, visit_start, visit_end, status, eam_visit_id, approver_id,
    approver_name, approved_at, reject_reason, checked_in_at, checked_out_at, remark,
    created_at, updated_at) VALUES
 ('vis_demo_001', 'tnt_demo', 'VS-2026-0001', '陈晓', '云启科技', '13900001001', 'u_zhangsan',
  '张三', '接口联调沟通', TIMESTAMP '2026-12-19 09:00:00', TIMESTAMP '2026-12-19 18:00:00',
  'APPROVED', 'eam_visit_demo_001', 'u_tadmin', '租户管理员', TIMESTAMP '2026-12-18 10:00:00',
  NULL, NULL, NULL, '需前台登记证件',
  TIMESTAMP '2026-12-18 09:30:00', TIMESTAMP '2026-12-18 10:00:00'),
 ('vis_demo_002', 'tnt_demo', 'VS-2026-0002', '刘敏', '恒信会计师事务所', '13900001002',
  'u_tadmin', '租户管理员', '年度审计', TIMESTAMP '2026-12-19 08:30:00',
  TIMESTAMP '2026-12-19 17:30:00', 'CHECKED_IN', 'eam_visit_demo_002', 'u_tadmin',
  '租户管理员', TIMESTAMP '2026-12-17 16:00:00', NULL, TIMESTAMP '2026-12-19 08:35:00', NULL,
  NULL, TIMESTAMP '2026-12-17 15:00:00', TIMESTAMP '2026-12-19 08:35:00'),
 ('vis_demo_003', 'tnt_demo', 'VS-2026-0003', '周涛', '应聘者', '13900001003', 'u_tadmin',
  '租户管理员', '研发岗位面试', TIMESTAMP '2026-12-20 14:00:00',
  TIMESTAMP '2026-12-20 16:00:00', 'REJECTED', NULL, 'u_tadmin', '租户管理员',
  TIMESTAMP '2026-12-18 11:00:00', '面试时间调整，请重新提交', NULL, NULL, NULL,
  TIMESTAMP '2026-12-18 10:30:00', TIMESTAMP '2026-12-18 11:00:00'),
 ('vis_second_001', 'tnt_second', 'VS-2026-1001', '吴强', '设备供应商', '13900002001',
  'u_lisi', '李四', '设备验收', TIMESTAMP '2026-12-22 09:00:00',
  TIMESTAMP '2026-12-22 17:00:00', 'PENDING', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO oac_admin_access_pass (id, tenant_id, visitor_id, pass_no, gate_id, area,
    valid_from, valid_to, status, eam_access_id, issued_by, issued_by_name, issued_at,
    revoked_by, revoked_at, remark, created_at, updated_at) VALUES
 ('pass_demo_001', 'tnt_demo', 'vis_demo_001', 'AP-2026-0001', 'eam_gate_demo_001',
  'A 座 5 层研发区', TIMESTAMP '2026-12-19 09:00:00', TIMESTAMP '2026-12-19 18:00:00',
  'ISSUED', 'eam_access_demo_001', 'u_tadmin', '租户管理员', TIMESTAMP '2026-12-18 10:05:00',
  NULL, NULL, '仅限研发区', TIMESTAMP '2026-12-18 10:05:00',
  TIMESTAMP '2026-12-18 10:05:00'),
 ('pass_demo_002', 'tnt_demo', 'vis_demo_002', 'AP-2026-0002', 'eam_gate_demo_002',
  'A 座 3 层财务区', TIMESTAMP '2026-12-19 08:30:00', TIMESTAMP '2026-12-19 17:30:00',
  'ISSUED', 'eam_access_demo_002', 'u_tadmin', '租户管理员', TIMESTAMP '2026-12-17 16:05:00',
  NULL, NULL, '审计期间有效', TIMESTAMP '2026-12-17 16:05:00',
  TIMESTAMP '2026-12-17 16:05:00'),
 ('pass_second_001', 'tnt_second', 'vis_second_001', 'AP-2026-1001', 'eam_gate_second_001',
  '生产基地 1 层', TIMESTAMP '2026-12-22 09:00:00', TIMESTAMP '2026-12-22 17:00:00',
  'REVOKED', 'eam_access_second_001', 'u_lisi', '李四', TIMESTAMP '2026-12-18 09:10:00',
  'u_lisi', TIMESTAMP '2026-12-18 09:20:00', '行程取消', TIMESTAMP '2026-12-18 09:10:00',
  TIMESTAMP '2026-12-18 09:20:00');

INSERT INTO oac_admin_supply_item (id, tenant_id, code, name, category, unit, unit_price,
    scm_material_code, safety_stock, status, created_at, updated_at) VALUES
 ('sup_demo_001', 'tnt_demo', 'OFF-A4', 'A4 复印纸', 'PAPER', '包', 25.00,
  'scm_material_demo_a4', 50, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('sup_demo_002', 'tnt_demo', 'OFF-PEN', '黑色签字笔', 'STATIONERY', '支', 3.50,
  'scm_material_demo_pen', 200, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('sup_demo_003', 'tnt_demo', 'OFF-FILE', '文件夹', 'STATIONERY', '个', 8.00,
  'scm_material_demo_file', 100, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('sup_second_001', 'tnt_second', 'MFG-GLOVE', '劳保手套', 'PPE', '双', 6.00,
  'scm_material_second_glove', 300, 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO oac_admin_supply_request (id, tenant_id, request_no, requester_id, requester_name,
    department_id, purpose, status, total_quantity, total_amount, approver_id, approver_name,
    approved_at, reject_reason, issued_at, warehouse_id, created_at, updated_at) VALUES
 ('sreq_demo_001', 'tnt_demo', 'SR-2026-0001', 'u_zhangsan', '张三', 'dept_demo_rd',
  '研发中心季度办公用品补充', 'PENDING', 25, 185.00, NULL, NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('sreq_demo_002', 'tnt_demo', 'SR-2026-0002', 'u_tadmin', '租户管理员', NULL,
  '行政部日常领用', 'ISSUED', 22, 210.00, 'u_tadmin', '租户管理员',
  TIMESTAMP '2026-12-15 10:00:00', NULL, TIMESTAMP '2026-12-16 14:00:00', 'wh_demo_01',
  TIMESTAMP '2026-12-14 09:00:00', TIMESTAMP '2026-12-16 14:00:00'),
 ('sreq_second_001', 'tnt_second', 'SR-2026-1001', 'u_lisi', '李四', 'dept_second_prod',
  '产线劳保用品补充', 'PENDING', 100, 600.00, NULL, NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO oac_admin_supply_request_line (id, tenant_id, request_id, item_id, item_code,
    item_name, unit, quantity, issued_quantity, unit_price, amount, warehouse_id,
    scm_stock_ref) VALUES
 ('srl_demo_001', 'tnt_demo', 'sreq_demo_001', 'sup_demo_001', 'OFF-A4', 'A4 复印纸', '包',
  5, 0, 25.00, 125.00, 'wh_demo_01', 'scm_stock_demo_a4_01'),
 ('srl_demo_002', 'tnt_demo', 'sreq_demo_001', 'sup_demo_002', 'OFF-PEN', '黑色签字笔', '支',
  20, 0, 3.00, 60.00, 'wh_demo_01', 'scm_stock_demo_pen_01'),
 ('srl_demo_003', 'tnt_demo', 'sreq_demo_002', 'sup_demo_003', 'OFF-FILE', '文件夹', '个',
  20, 20, 8.00, 160.00, 'wh_demo_01', 'scm_stock_demo_file_01'),
 ('srl_demo_004', 'tnt_demo', 'sreq_demo_002', 'sup_demo_001', 'OFF-A4', 'A4 复印纸', '包',
  2, 2, 25.00, 50.00, 'wh_demo_01', 'scm_stock_demo_a4_02'),
 ('srl_second_001', 'tnt_second', 'sreq_second_001', 'sup_second_001', 'MFG-GLOVE',
  '劳保手套', '双', 100, 0, 6.00, 600.00, 'wh_second_01', 'scm_stock_second_glove_01');

INSERT INTO oac_admin_supply_issue (id, tenant_id, issue_no, request_id, request_no,
    warehouse_id, total_quantity, amount, status, issued_by, issued_by_name, issued_at, remark,
    created_at) VALUES
 ('siss_demo_001', 'tnt_demo', 'SI-2026-0001', 'sreq_demo_002', 'SR-2026-0002', 'wh_demo_01',
  22, 210.00, 'ISSUED', 'u_tadmin', '租户管理员', TIMESTAMP '2026-12-16 14:00:00',
  '行政部日常领用出库', TIMESTAMP '2026-12-16 14:00:00');

INSERT INTO oac_admin_meal_menu (id, tenant_id, menu_date, meal_type, items, price, cutoff_time,
    status, created_at, updated_at) VALUES
 ('menu_demo_001', 'tnt_demo', DATE '2026-12-19', 'LUNCH', '红烧鸡腿 / 清炒时蔬 / 米饭 / 例汤',
  25.00, '10:30', 'OPEN', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 08:00:00'),
 ('menu_demo_002', 'tnt_demo', DATE '2026-12-19', 'DINNER', '番茄牛腩 / 蒜蓉西兰花 / 米饭',
  28.00, '15:30', 'OPEN', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 08:00:00'),
 ('menu_demo_003', 'tnt_demo', DATE '2026-12-18', 'LUNCH', '糖醋排骨 / 炒青菜 / 米饭',
  25.00, '10:30', 'CLOSED', TIMESTAMP '2026-12-17 08:00:00', TIMESTAMP '2026-12-18 11:00:00'),
 ('menu_second_001', 'tnt_second', DATE '2026-12-19', 'LUNCH', '红烧肉 / 炒土豆丝 / 米饭',
  20.00, '10:30', 'OPEN', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-18 08:00:00');

INSERT INTO oac_admin_meal_order (id, tenant_id, order_no, menu_id, menu_date, meal_type,
    user_id, user_name, department_id, quantity, unit_price, amount, subsidy_amount, status,
    remark, created_at, updated_at) VALUES
 ('mo_demo_001', 'tnt_demo', 'MO-2026-0001', 'menu_demo_001', DATE '2026-12-19', 'LUNCH',
  'u_zhangsan', '张三', 'dept_demo_rd', 1, 25.00, 25.00, 20.00, 'ORDERED', '不要辣',
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('mo_demo_002', 'tnt_demo', 'MO-2026-0002', 'menu_demo_003', DATE '2026-12-18', 'LUNCH',
  'u_zhangsan', '张三', 'dept_demo_rd', 1, 25.00, 25.00, 20.00, 'CONSUMED', NULL,
  TIMESTAMP '2026-12-17 09:00:00', TIMESTAMP '2026-12-18 12:30:00'),
 ('mo_demo_003', 'tnt_demo', 'MO-2026-0003', 'menu_demo_001', DATE '2026-12-19', 'LUNCH',
  'u_tadmin', '租户管理员', NULL, 2, 25.00, 50.00, 40.00, 'ORDERED', '两位访客用餐',
  TIMESTAMP '2026-12-18 09:10:00', TIMESTAMP '2026-12-18 09:10:00'),
 ('mo_second_001', 'tnt_second', 'MO-2026-1001', 'menu_second_001', DATE '2026-12-19', 'LUNCH',
  'u_lisi', '李四', 'dept_second_prod', 1, 20.00, 20.00, 15.00, 'ORDERED', NULL,
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO oac_admin_meal_subsidy (id, tenant_id, period, user_id, user_name, department_id,
    order_count, meal_count, amount, status, generated_at, issued_at, created_at) VALUES
 ('msub_demo_001', 'tnt_demo', '2026-11', 'u_zhangsan', '张三', 'dept_demo_rd',
  18, 18, 360.00, 'ISSUED', TIMESTAMP '2026-12-01 09:00:00',
  TIMESTAMP '2026-12-05 10:00:00', TIMESTAMP '2026-12-01 09:00:00'),
 ('msub_demo_002', 'tnt_demo', '2026-11', 'u_tadmin', '租户管理员', NULL,
  12, 14, 280.00, 'ISSUED', TIMESTAMP '2026-12-01 09:00:00',
  TIMESTAMP '2026-12-05 10:00:00', TIMESTAMP '2026-12-01 09:00:00'),
 ('msub_second_001', 'tnt_second', '2026-11', 'u_lisi', '李四', 'dept_second_prod',
  20, 20, 300.00, 'PENDING', TIMESTAMP '2026-12-01 09:00:00', NULL,
  TIMESTAMP '2026-12-01 09:00:00');

INSERT INTO oac_admin_dorm_room (id, tenant_id, building, room_no, capacity, occupied, gender,
    status, remark, created_at, updated_at) VALUES
 ('dorm_demo_001', 'tnt_demo', '人才公寓 1 号楼', 'A101', 4, 2, 'MALE', 'ACTIVE', '近地铁',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dorm_demo_002', 'tnt_demo', '人才公寓 1 号楼', 'A102', 2, 2, 'FEMALE', 'FULL', NULL,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dorm_demo_003', 'tnt_demo', '人才公寓 2 号楼', 'B201', 4, 0, 'MIXED', 'ACTIVE', '新装修',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dorm_second_001', 'tnt_second', '制造基地宿舍', 'C101', 6, 1, 'MALE', 'ACTIVE', NULL,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO oac_admin_dorm_assignment (id, tenant_id, room_id, building, room_no, bed_no,
    employee_id, employee_name, department_id, check_in_date, check_out_date, status, remark,
    created_at, updated_at) VALUES
 ('da_demo_001', 'tnt_demo', 'dorm_demo_001', '人才公寓 1 号楼', 'A101', '1',
  'u_zhangsan', '张三', 'dept_demo_rd', DATE '2026-12-01', NULL, 'ACTIVE', '新员工过渡住宿',
  TIMESTAMP '2026-12-01 09:00:00', TIMESTAMP '2026-12-01 09:00:00'),
 ('da_demo_002', 'tnt_demo', 'dorm_demo_001', '人才公寓 1 号楼', 'A101', '2',
  'u_wangwu', '王五', 'dept_demo_rd', DATE '2026-11-01', DATE '2026-12-15', 'CHECKED_OUT',
  '已退宿', TIMESTAMP '2026-11-01 09:00:00', TIMESTAMP '2026-12-15 09:00:00'),
 ('da_demo_003', 'tnt_demo', 'dorm_demo_002', '人才公寓 1 号楼', 'A102', '1',
  'u_zhaoliu', '赵六', 'dept_demo_fin', DATE '2026-12-05', NULL, 'ACTIVE', NULL,
  TIMESTAMP '2026-12-05 09:00:00', TIMESTAMP '2026-12-05 09:00:00'),
 ('da_second_001', 'tnt_second', 'dorm_second_001', '制造基地宿舍', 'C101', '1',
  'u_lisi', '李四', 'dept_second_prod', DATE '2026-12-01', NULL, 'ACTIVE', NULL,
  TIMESTAMP '2026-12-01 09:00:00', TIMESTAMP '2026-12-01 09:00:00');

INSERT INTO oac_admin_expense (id, tenant_id, expense_no, category, title, amount, occurred_on,
    department_id, applicant_id, applicant_name, status, description, approver_id,
    approver_name, approved_at, reject_reason, claim_id, submitted_at, created_at, updated_at)
VALUES
 ('exp_demo_001', 'tnt_demo', 'AE-2026-0001', 'VEHICLE', '客户拜访用车油费', 320.00,
  DATE '2026-12-17', 'dept_demo_rd', 'u_zhangsan', '张三', 'PENDING',
  '苏州供应商走访往返油费', NULL, NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-18 09:00:00',
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('exp_demo_002', 'tnt_demo', 'AE-2026-0002', 'OFFICE', '行政办公用品采购', 860.00,
  DATE '2026-12-10', NULL, 'u_tadmin', '租户管理员', 'APPROVED',
  '第四季度办公用品集中采购', 'u_tadmin', '租户管理员', TIMESTAMP '2026-12-11 10:00:00',
  NULL, NULL, TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00',
  TIMESTAMP '2026-12-11 10:00:00'),
 ('exp_demo_003', 'tnt_demo', 'AE-2026-0003', 'MEAL', '年度技术分享会餐费', 1500.00,
  DATE '2026-12-26', NULL, 'u_tadmin', '租户管理员', 'DRAFT', '分享会午餐与茶歇',
  NULL, NULL, NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-18 11:00:00',
  TIMESTAMP '2026-12-18 11:00:00'),
 ('exp_second_001', 'tnt_second', 'AE-2026-1001', 'DORM', '宿舍水电费', 460.00,
  DATE '2026-12-15', 'dept_second_prod', 'u_lisi', '李四', 'PENDING', '12 月宿舍水电',
  NULL, NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-18 09:00:00',
  TIMESTAMP '2026-12-18 09:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO oac_admin_expense_claim (id, tenant_id, claim_no, period, expense_count,
    total_amount, status, expense_report_id, submitted_at, reimbursed_at, remark, created_at,
    updated_at) VALUES
 ('claim_demo_001', 'tnt_demo', 'AC-2026-0001', '2026-11', 6, 3260.00, 'SUBMITTED',
  'expense_report_demo_001', TIMESTAMP '2026-12-05 10:00:00', NULL, '11 月行政费用归集',
  TIMESTAMP '2026-12-03 09:00:00', TIMESTAMP '2026-12-05 10:00:00'),
 ('claim_second_001', 'tnt_second', 'AC-2026-1001', '2026-11', 3, 1280.00, 'COLLECTED',
  NULL, NULL, NULL, '制造基地 11 月行政费用归集', TIMESTAMP '2026-12-03 09:00:00',
  TIMESTAMP '2026-12-03 09:00:00');

INSERT INTO oac_admin_service_catalog (id, tenant_id, code, name, category, sla_hours,
    description, status, created_at, updated_at) VALUES
 ('cat_srv_001', 'tnt_demo', 'REPAIR', '办公设施报修', 'REPAIR', 4,
  '工位、照明、空调与门禁等办公设施报修', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('cat_srv_002', 'tnt_demo', 'CLEANING', '保洁与绿植', 'CLEANING', 8,
  '会议室保洁、工位清洁与绿植维护', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('cat_srv_003', 'tnt_demo', 'MEETING', '会议室支持', 'MEETING', 2,
  '会议室设备调试、茶歇与访客接待支持', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('cat_srv_second_001', 'tnt_second', 'REPAIR', '生产区设施报修', 'REPAIR', 6,
  '生产区照明与更衣室设施报修', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO oac_admin_ticket (id, tenant_id, ticket_no, catalog_id, catalog_name, title,
    description, priority, requester_id, requester_name, department_id, location, assignee_id,
    assignee_name, status, submitted_at, accepted_at, completed_at, closed_at, solution, rating,
    remark, created_at, updated_at) VALUES
 ('tk_demo_001', 'tnt_demo', 'AT-2026-0001', 'cat_srv_001', '办公设施报修', '研发区空调不制冷',
  'B 座 5 层研发区空调出风不凉，影响办公', 'HIGH', 'u_zhangsan', '张三', 'dept_demo_rd',
  'B 座 5 层', NULL, NULL, 'SUBMITTED', TIMESTAMP '2026-12-18 14:00:00', NULL, NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2026-12-18 14:00:00', TIMESTAMP '2026-12-18 14:00:00'),
 ('tk_demo_002', 'tnt_demo', 'AT-2026-0002', 'cat_srv_003', '会议室支持', '董事会会议室投屏调试',
  '12 月 22 日经营分析会需提前调试投屏与视频会议', 'MEDIUM', 'u_tadmin', '租户管理员', NULL,
  'A 座 12 层', 'u_tadmin', '租户管理员', 'ACCEPTED', TIMESTAMP '2026-12-17 09:00:00',
  TIMESTAMP '2026-12-17 09:30:00', NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-17 09:00:00', TIMESTAMP '2026-12-17 09:30:00'),
 ('tk_demo_003', 'tnt_demo', 'AT-2026-0003', 'cat_srv_002', '保洁与绿植', '前台绿植更换',
  '前台两盆绿植枯萎，请更换', 'LOW', 'u_tadmin', '租户管理员', NULL, 'A 座 1 层前台',
  'u_tadmin', '租户管理员', 'COMPLETED', TIMESTAMP '2026-12-12 10:00:00',
  TIMESTAMP '2026-12-12 10:20:00', TIMESTAMP '2026-12-12 15:00:00', NULL,
  '已更换两盆绿植并完成现场清理', 5, NULL, TIMESTAMP '2026-12-12 10:00:00',
  TIMESTAMP '2026-12-12 15:00:00'),
 ('tk_second_001', 'tnt_second', 'AT-2026-1001', 'cat_srv_second_001', '生产区设施报修',
  '更衣室照明故障', '更衣室两盏灯不亮', 'HIGH', 'u_lisi', '李四', 'dept_second_prod',
  '生产基地 1 层', NULL, NULL, 'SUBMITTED', TIMESTAMP '2026-12-18 15:00:00', NULL, NULL,
  NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-18 15:00:00', TIMESTAMP '2026-12-18 15:00:00');

INSERT INTO oac_admin_ticket_log (id, tenant_id, ticket_id, action, operator_id, operator_name,
    detail, occurred_at) VALUES
 ('tkl_demo_001', 'tnt_demo', 'tk_demo_001', 'SUBMIT', 'u_zhangsan', '张三',
  '提交工单：研发区空调不制冷', TIMESTAMP '2026-12-18 14:00:00'),
 ('tkl_demo_002', 'tnt_demo', 'tk_demo_002', 'SUBMIT', 'u_tadmin', '租户管理员',
  '提交工单：董事会会议室投屏调试', TIMESTAMP '2026-12-17 09:00:00'),
 ('tkl_demo_003', 'tnt_demo', 'tk_demo_002', 'ACCEPT', 'u_tadmin', '租户管理员',
  '受理工单，安排行政专员现场支持', TIMESTAMP '2026-12-17 09:30:00'),
 ('tkl_demo_004', 'tnt_demo', 'tk_demo_003', 'SUBMIT', 'u_tadmin', '租户管理员',
  '提交工单：前台绿植更换', TIMESTAMP '2026-12-12 10:00:00'),
 ('tkl_demo_005', 'tnt_demo', 'tk_demo_003', 'ACCEPT', 'u_tadmin', '租户管理员',
  '受理工单', TIMESTAMP '2026-12-12 10:20:00'),
 ('tkl_demo_006', 'tnt_demo', 'tk_demo_003', 'COMPLETE', 'u_tadmin', '租户管理员',
  '已完成绿植更换与现场清理', TIMESTAMP '2026-12-12 15:00:00'),
 ('tkl_second_001', 'tnt_second', 'tk_second_001', 'SUBMIT', 'u_lisi', '李四',
  '提交工单：更衣室照明故障', TIMESTAMP '2026-12-18 15:00:00');
