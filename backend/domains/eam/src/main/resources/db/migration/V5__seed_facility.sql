-- 设施与空间演示种子（租户 tnt_demo / tnt_second）。
-- 覆盖楼宇楼层房间与工位（在用工位/空置/维护中）、会议室与预约（已预约/已结束/已取消）、
-- 门禁权限与通行记录（放行/拒绝）、访客全状态（待审核/已登记/已离场/已取消）、
-- 能耗表计与两期抄表（已分摊 2026-11，2026-12 留待分摊验证）、
-- 物业工单全流程状态（待受理/已受理/处理中/已完工/已闭环）。
-- 两个演示租户数据独立，用于跨租户隔离验证。

-- ---------------------------------------------------------------- 楼宇 / 楼层 / 房间（tnt_demo）

INSERT INTO eam_building (id, tenant_id, code, name, address, manager, area_sqm, status, remark,
                          created_at, updated_at)
VALUES
 ('bld_demo_hq', 'tnt_demo', 'BLD-HQ', '上海总部大厦', '上海市浦东新区张江路 88 号', '王五',
  7800.00, 'ACTIVE', '集团总部与研发办公主楼',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('bld_demo_rd', 'tnt_demo', 'BLD-RD', '上海研发中心大楼', '上海市浦东新区张江路 88 号 3 号楼', '赵六',
  4200.00, 'ACTIVE', '研发与洁净实验室',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('bld_demo_sz', 'tnt_demo', 'BLD-SZ', '深圳分公司大厦', '深圳市南山区科技南路 18 号', '陈十',
  2600.00, 'ACTIVE', '华南区域办公',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_floor (id, tenant_id, building_id, code, name, floor_no, area_sqm, status, remark,
                       created_at, updated_at)
VALUES
 ('flr_demo_hq5', 'tnt_demo', 'bld_demo_hq', 'F5', '5F 行政办公层', 5, 2600.00, 'ACTIVE',
  '行政、人力与财务', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('flr_demo_hq6', 'tnt_demo', 'bld_demo_hq', 'F6', '6F 研发办公层', 6, 2600.00, 'ACTIVE',
  '研发中心与产品团队', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('flr_demo_rd3', 'tnt_demo', 'bld_demo_rd', 'F3', '3F 研发中心', 3, 2100.00, 'ACTIVE',
  '研发开敞区与实验室', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('flr_demo_sz8', 'tnt_demo', 'bld_demo_sz', 'F8', '8F 深圳办公层', 8, 1300.00, 'ACTIVE',
  '华南区域办公区', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_room (id, tenant_id, building_id, floor_id, code, name, room_type, area_sqm,
                      capacity, status, remark, created_at, updated_at)
VALUES
 ('room_demo_hq501', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'RM-HQ-501', '5F 大会议室',
  'MEETING', 68.00, 24, 'ACTIVE', '含视频会议终端与无线投屏',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('room_demo_hq502', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'RM-HQ-502', '5F 培训室',
  'MEETING', 120.00, 40, 'ACTIVE', '投影、白板与扩音设备',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('room_demo_hq503', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'RM-HQ-503', '5F 开放办公区',
  'OFFICE', 480.00, 60, 'ACTIVE', '行政与职能团队固定工位',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('room_demo_hq601', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq6', 'RM-HQ-601', '6F 研发办公区',
  'OFFICE', 520.00, 72, 'ACTIVE', '研发中心开敞办公',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('room_demo_rd301', 'tnt_demo', 'bld_demo_rd', 'flr_demo_rd3', 'RM-RD-301', '研发开敞区',
  'OFFICE', 600.00, 80, 'ACTIVE', '研发与测试混编工位',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('room_demo_sz801', 'tnt_demo', 'bld_demo_sz', 'flr_demo_sz8', 'RM-SZ-801', '深圳办公区',
  'OFFICE', 420.00, 48, 'ACTIVE', '华南区域办公',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

-- ---------------------------------------------------------------- 工位（tnt_demo：13 个工位，7 在用 / 5 空置 / 1 维护）

INSERT INTO eam_workstation (id, tenant_id, building_id, floor_id, room_id, code, zone_name,
                             seat_type, status, occupant_id, occupant_name, department_id,
                             department_name, assigned_at, remark, created_at, updated_at)
VALUES
 ('ws_demo_501', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'room_demo_hq503', 'WS-HQ-501',
  '行政一区', 'FIXED', 'OCCUPIED', 'u_wangwu', '王五', 'dept_demo_hq', '集团总部',
  TIMESTAMP '2026-01-05 09:00:00', '靠窗固定工位',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ws_demo_502', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'room_demo_hq503', 'WS-HQ-502',
  '行政一区', 'FIXED', 'OCCUPIED', 'u_zhengjiu', '郑九', 'dept_demo_hr', '人力资源部',
  TIMESTAMP '2026-02-01 09:00:00', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-02-01 09:00:00'),
 ('ws_demo_503', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'room_demo_hq503', 'WS-HQ-503',
  '行政二区', 'FLEX', 'VACANT', NULL, NULL, NULL, NULL, NULL, '共享弹性工位',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('ws_demo_504', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'room_demo_hq503', 'WS-HQ-504',
  '行政二区', 'FLEX', 'VACANT', NULL, NULL, NULL, NULL, NULL, '共享弹性工位',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('ws_demo_601', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq6', 'room_demo_hq601', 'WS-HQ-601',
  '研发一区', 'FIXED', 'OCCUPIED', 'u_zhangsan', '张三', 'dept_demo_rd', '研发中心',
  TIMESTAMP '2026-01-05 09:00:00', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ws_demo_602', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq6', 'room_demo_hq601', 'WS-HQ-602',
  '研发一区', 'FIXED', 'OCCUPIED', 'u_lisi', '李四', 'dept_demo_rd', '研发中心',
  TIMESTAMP '2026-01-05 09:00:00', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ws_demo_603', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq6', 'room_demo_hq601', 'WS-HQ-603',
  '研发二区', 'HOT_DESK', 'VACANT', NULL, NULL, NULL, NULL, NULL, '热桌工位，需按天预约',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('ws_demo_604', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq6', 'room_demo_hq601', 'WS-HQ-604',
  '研发二区', 'FIXED', 'MAINTENANCE', NULL, NULL, NULL, NULL, NULL, '工位改造，暂停分配',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-12-10 09:00:00'),
 ('ws_demo_301', 'tnt_demo', 'bld_demo_rd', 'flr_demo_rd3', 'room_demo_rd301', 'WS-RD-301',
  '研发开敞区', 'FIXED', 'OCCUPIED', 'u_zhaoliu', '赵六', 'dept_demo_rd', '研发中心',
  TIMESTAMP '2026-03-02 09:00:00', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-03-02 09:00:00'),
 ('ws_demo_302', 'tnt_demo', 'bld_demo_rd', 'flr_demo_rd3', 'room_demo_rd301', 'WS-RD-302',
  '研发开敞区', 'FIXED', 'OCCUPIED', 'u_sunqi', '孙七', 'dept_demo_rd', '研发中心',
  TIMESTAMP '2026-03-02 09:00:00', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-03-02 09:00:00'),
 ('ws_demo_303', 'tnt_demo', 'bld_demo_rd', 'flr_demo_rd3', 'room_demo_rd301', 'WS-RD-303',
  '研发开敞区', 'HOT_DESK', 'VACANT', NULL, NULL, NULL, NULL, NULL, '访客与轮岗工位',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('ws_demo_801', 'tnt_demo', 'bld_demo_sz', 'flr_demo_sz8', 'room_demo_sz801', 'WS-SZ-801',
  '深圳办公区', 'FIXED', 'OCCUPIED', 'u_chenshi', '陈十', 'dept_demo_hq', '集团总部',
  TIMESTAMP '2026-04-01 09:00:00', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-04-01 09:00:00'),
 ('ws_demo_802', 'tnt_demo', 'bld_demo_sz', 'flr_demo_sz8', 'room_demo_sz801', 'WS-SZ-802',
  '深圳办公区', 'FLEX', 'VACANT', NULL, NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

-- ---------------------------------------------------------------- 会议室与预约（tnt_demo）

INSERT INTO eam_meeting_room (id, tenant_id, building_id, floor_id, room_id, code, name, capacity,
                              equipment, open_time, close_time, min_duration_minutes,
                              max_duration_minutes, advance_days, allow_weekend, status, remark,
                              created_at, updated_at)
VALUES
 ('mr_demo_501', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'room_demo_hq501', 'MR-501',
  '5F 大会议室', 24, '视频会议终端 / 无线投屏 / 白板', TIME '08:30:00', TIME '19:00:00',
  30, 240, 30, FALSE, 'ACTIVE', '工作日开放，需提前 30 天内预约',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('mr_demo_502', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq5', 'room_demo_hq502', 'MR-502',
  '5F 培训室', 40, '投影 / 白板 / 扩音', TIME '08:30:00', TIME '18:00:00',
  60, 480, 30, FALSE, 'ACTIVE', '培训与大型宣讲',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('mr_demo_601', 'tnt_demo', 'bld_demo_hq', 'flr_demo_hq6', 'room_demo_hq601', 'MR-601',
  '6F 洽谈室', 8, '白板 / 显示屏', TIME '09:00:00', TIME '18:30:00',
  15, 120, 14, TRUE, 'ACTIVE', '小组讨论与面试',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('mr_demo_801', 'tnt_demo', 'bld_demo_sz', 'flr_demo_sz8', 'room_demo_sz801', 'MR-801',
  '深圳 8F 会议室', 12, '视频会议 / 白板', TIME '09:00:00', TIME '18:00:00',
  30, 180, 14, TRUE, 'ACTIVE', '深圳区域会议',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_room_booking (id, tenant_id, meeting_room_id, room_code, room_name, building_id,
                              floor_id, title, organizer_id, organizer_name, department_name,
                              booking_date, start_time, end_time, attendee_count, status,
                              event_id, cancel_reason, remark, created_at, updated_at)
VALUES
 ('bkg_demo_001', 'tnt_demo', 'mr_demo_501', 'MR-501', '5F 大会议室', 'bld_demo_hq',
  'flr_demo_hq5', '2026 年度经营分析会', 'u_wangwu', '王五', '集团总部', DATE '2026-12-18',
  TIME '09:00:00', TIME '11:00:00', 18, 'FINISHED', 'evt_demo_bkg_001', NULL, '年度复盘',
  TIMESTAMP '2026-12-15 10:00:00', TIMESTAMP '2026-12-18 11:05:00'),
 ('bkg_demo_002', 'tnt_demo', 'mr_demo_502', 'MR-502', '5F 培训室', 'bld_demo_hq',
  'flr_demo_hq5', '研发中心技术分享', 'u_zhangsan', '张三', '研发中心', DATE '2026-12-19',
  TIME '14:00:00', TIME '16:00:00', 26, 'BOOKED', 'evt_demo_bkg_002', NULL, '微服务治理专题',
  TIMESTAMP '2026-12-16 09:30:00', TIMESTAMP '2026-12-16 09:30:00'),
 ('bkg_demo_003', 'tnt_demo', 'mr_demo_601', 'MR-601', '6F 洽谈室', 'bld_demo_hq',
  'flr_demo_hq6', '供应商合作洽谈', 'u_zhaoliu', '赵六', '研发中心', DATE '2026-12-19',
  TIME '10:00:00', TIME '11:00:00', 6, 'BOOKED', 'evt_demo_bkg_003', NULL, NULL,
  TIMESTAMP '2026-12-17 15:00:00', TIMESTAMP '2026-12-17 15:00:00'),
 ('bkg_demo_004', 'tnt_demo', 'mr_demo_501', 'MR-501', '5F 大会议室', 'bld_demo_hq',
  'flr_demo_hq5', '市场活动复盘', 'u_wangwu', '王五', '集团总部', DATE '2026-12-20',
  TIME '15:00:00', TIME '16:00:00', 12, 'CANCELLED', NULL, '主讲人临时出差',
  '已释放时段', TIMESTAMP '2026-12-17 11:00:00', TIMESTAMP '2026-12-18 09:00:00');

-- ---------------------------------------------------------------- 门禁权限与通行记录（tnt_demo）

INSERT INTO eam_access_rule (id, tenant_id, subject_type, subject_id, subject_name, building_id,
                             floor_id, zone_name, valid_from, valid_to, time_start, time_end,
                             status, remark, created_at, updated_at)
VALUES
 ('rule_demo_001', 'tnt_demo', 'EMPLOYEE', 'u_zhangsan', '张三', 'bld_demo_hq', 'flr_demo_hq6',
  '研发一区', DATE '2026-01-01', DATE '2027-12-31', TIME '08:00:00', TIME '20:00:00',
  'ACTIVE', '研发中心常驻人员', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('rule_demo_002', 'tnt_demo', 'DEPARTMENT', 'dept_demo_rd', '研发中心', 'bld_demo_rd', NULL,
  NULL, DATE '2026-01-01', DATE '2027-06-30', NULL, NULL, 'ACTIVE', '研发中心整栋授权',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('rule_demo_003', 'tnt_demo', 'EMPLOYEE', 'u_chenshi', '陈十', 'bld_demo_sz', 'flr_demo_sz8',
  NULL, DATE '2026-01-01', DATE '2027-12-31', TIME '08:00:00', TIME '21:00:00', 'ACTIVE',
  '深圳区域负责人', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('rule_demo_004', 'tnt_demo', 'EMPLOYEE', 'u_sunqi', '孙七', 'bld_demo_hq', 'flr_demo_hq5',
  NULL, DATE '2026-01-01', DATE '2026-06-30', TIME '08:00:00', TIME '20:00:00', 'DISABLED',
  '已调岗，权限停用', TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-07-01 00:00:00');

INSERT INTO eam_access_record (id, tenant_id, subject_type, subject_id, subject_name, building_id,
                               floor_id, device_id, device_name, pass_direction, result, reason,
                               occurred_at, created_at)
VALUES
 ('acc_demo_001', 'tnt_demo', 'EMPLOYEE', 'u_zhangsan', '张三', 'bld_demo_hq', 'flr_demo_hq6',
  'dev_hq6_east', '门禁-6F 东', 'IN', 'ALLOWED', NULL,
  TIMESTAMP '2026-12-19 08:52:00', TIMESTAMP '2026-12-19 08:52:00'),
 ('acc_demo_002', 'tnt_demo', 'EMPLOYEE', 'u_sunqi', '孙七', 'bld_demo_hq', 'flr_demo_hq5',
  'dev_hq5_east', '门禁-5F 东', 'IN', 'DENIED', '无有效门禁权限',
  TIMESTAMP '2026-12-19 08:58:00', TIMESTAMP '2026-12-19 08:58:00'),
 ('acc_demo_003', 'tnt_demo', 'EMPLOYEE', 'u_wangwu', '王五', 'bld_demo_hq', 'flr_demo_hq5',
  'dev_hq5_east', '门禁-5F 东', 'OUT', 'ALLOWED', NULL,
  TIMESTAMP '2026-12-18 18:30:00', TIMESTAMP '2026-12-18 18:30:00');

-- ---------------------------------------------------------------- 访客（tnt_demo）

INSERT INTO eam_visitor (id, tenant_id, visit_no, visitor_name, visitor_phone, visitor_company,
                         host_id, host_name, host_department, purpose, building_id, floor_id,
                         room_id, scheduled_start, scheduled_end, status, badge_no,
                         checked_in_at, checked_out_at, event_id, remark, created_at, updated_at)
VALUES
 ('vis_demo_001', 'tnt_demo', 'VS-2026-0001', '张伟', '13800001001', '云启信息技术有限公司',
  'u_zhangsan', '张三', '研发中心', '数据中台接口联调', 'bld_demo_hq', 'flr_demo_hq6',
  'room_demo_hq601', TIMESTAMP '2026-12-19 10:00:00', TIMESTAMP '2026-12-19 12:00:00',
  'REGISTERED', 'B-0001', NULL, NULL, NULL, '已登记，待闸机放行',
  TIMESTAMP '2026-12-18 16:00:00', TIMESTAMP '2026-12-19 08:30:00'),
 ('vis_demo_002', 'tnt_demo', 'VS-2026-0002', '刘洋', '13800001002', '华东智造集团有限公司',
  'u_wangwu', '王五', '集团总部', '年度框架协议洽谈', 'bld_demo_hq', 'flr_demo_hq5',
  'room_demo_hq501', TIMESTAMP '2026-12-20 09:30:00', TIMESTAMP '2026-12-20 11:00:00',
  'PENDING', NULL, NULL, NULL, NULL, '待行政审核', 
  TIMESTAMP '2026-12-19 09:10:00', TIMESTAMP '2026-12-19 09:10:00'),
 ('vis_demo_003', 'tnt_demo', 'VS-2026-0003', '陈静', '13800001003', '安永咨询有限公司',
  'u_zhengjiu', '郑九', '人力资源部', '组织效能咨询访谈', 'bld_demo_hq', 'flr_demo_hq5',
  'room_demo_hq502', TIMESTAMP '2026-12-18 14:00:00', TIMESTAMP '2026-12-18 16:00:00',
  'CHECKED_OUT', 'B-0003', TIMESTAMP '2026-12-18 14:05:00', TIMESTAMP '2026-12-18 15:40:00',
  'evt_demo_vis_003', '访谈顺利完成',
  TIMESTAMP '2026-12-17 10:00:00', TIMESTAMP '2026-12-18 15:40:00'),
 ('vis_demo_004', 'tnt_demo', 'VS-2026-0004', '周涛', '13800001004', '深圳智联科技有限公司',
  'u_chenshi', '陈十', '集团总部', '华南渠道合作沟通', 'bld_demo_sz', 'flr_demo_sz8',
  'room_demo_sz801', TIMESTAMP '2026-12-21 10:00:00', TIMESTAMP '2026-12-21 11:30:00',
  'CANCELLED', NULL, NULL, NULL, NULL, '访客行程变更',
  TIMESTAMP '2026-12-18 11:00:00', TIMESTAMP '2026-12-19 09:00:00');

-- ---------------------------------------------------------------- 能耗表计与抄表（tnt_demo）

INSERT INTO eam_energy_meter (id, tenant_id, meter_no, name, meter_type, building_id, floor_id,
                              unit, unit_price, status, remark, created_at, updated_at)
VALUES
 ('mtr_demo_hq_elec', 'tnt_demo', 'MET-HQ-ELEC', '总部用电总表', 'ELECTRICITY', 'bld_demo_hq',
  NULL, 'kWh', 0.8500, 'ACTIVE', '按楼层面积分摊',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('mtr_demo_hq_water', 'tnt_demo', 'MET-HQ-WATER', '总部用水总表', 'WATER', 'bld_demo_hq',
  NULL, 't', 4.2000, 'ACTIVE', '按楼层面积分摊',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('mtr_demo_rd_elec', 'tnt_demo', 'MET-RD-ELEC', '研发中心用电总表', 'ELECTRICITY',
  'bld_demo_rd', NULL, 'kWh', 0.8500, 'ACTIVE', '含洁净实验室动力电',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('mtr_demo_sz_elec', 'tnt_demo', 'MET-SZ-ELEC', '深圳用电总表', 'ELECTRICITY', 'bld_demo_sz',
  NULL, 'kWh', 0.9200, 'ACTIVE', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_energy_reading (id, tenant_id, meter_id, meter_no, period_no, reading_date,
                                previous_reading, current_reading, usage_amount, unit, reader,
                                remark, created_at)
VALUES
 ('read_demo_001', 'tnt_demo', 'mtr_demo_hq_elec', 'MET-HQ-ELEC', '2026-11', DATE '2026-11-30',
  128000.00, 136500.00, 8500.00, 'kWh', '物业抄表员', '11 月结算',
  TIMESTAMP '2026-11-30 18:00:00'),
 ('read_demo_002', 'tnt_demo', 'mtr_demo_hq_elec', 'MET-HQ-ELEC', '2026-12', DATE '2026-12-19',
  136500.00, 145200.00, 8700.00, 'kWh', '物业抄表员', '12 月抄表',
  TIMESTAMP '2026-12-19 09:00:00'),
 ('read_demo_003', 'tnt_demo', 'mtr_demo_hq_water', 'MET-HQ-WATER', '2026-11', DATE '2026-11-30',
  3200.00, 3350.00, 150.00, 't', '物业抄表员', NULL,
  TIMESTAMP '2026-11-30 18:00:00'),
 ('read_demo_004', 'tnt_demo', 'mtr_demo_hq_water', 'MET-HQ-WATER', '2026-12', DATE '2026-12-19',
  3350.00, 3490.00, 140.00, 't', '物业抄表员', '12 月抄表',
  TIMESTAMP '2026-12-19 09:00:00'),
 ('read_demo_005', 'tnt_demo', 'mtr_demo_rd_elec', 'MET-RD-ELEC', '2026-11', DATE '2026-11-30',
  86000.00, 91200.00, 5200.00, 'kWh', '物业抄表员', NULL,
  TIMESTAMP '2026-11-30 18:00:00'),
 ('read_demo_006', 'tnt_demo', 'mtr_demo_rd_elec', 'MET-RD-ELEC', '2026-12', DATE '2026-12-19',
  91200.00, 96800.00, 5600.00, 'kWh', '物业抄表员', '12 月抄表',
  TIMESTAMP '2026-12-19 09:00:00'),
 ('read_demo_007', 'tnt_demo', 'mtr_demo_sz_elec', 'MET-SZ-ELEC', '2026-12', DATE '2026-12-19',
  42000.00, 44800.00, 2800.00, 'kWh', '物业抄表员', '12 月抄表',
  TIMESTAMP '2026-12-19 09:00:00');

-- 2026-11 已按楼层面积分摊：总部 5F/6F 各 50%，研发中心单层 100%。
INSERT INTO eam_energy_allocation (id, tenant_id, period_no, building_id, building_name, floor_id,
                                   floor_name, meter_type, basis, share_ratio, usage_amount,
                                   allocated_amount, created_at)
VALUES
 ('alloc_demo_001', 'tnt_demo', '2026-11', 'bld_demo_hq', '上海总部大厦', 'flr_demo_hq5',
  '5F 行政办公层', 'ELECTRICITY', 'AREA', 0.500000, 4250.00, 3612.50,
  TIMESTAMP '2026-12-01 09:00:00'),
 ('alloc_demo_002', 'tnt_demo', '2026-11', 'bld_demo_hq', '上海总部大厦', 'flr_demo_hq6',
  '6F 研发办公层', 'ELECTRICITY', 'AREA', 0.500000, 4250.00, 3612.50,
  TIMESTAMP '2026-12-01 09:00:00'),
 ('alloc_demo_003', 'tnt_demo', '2026-11', 'bld_demo_hq', '上海总部大厦', 'flr_demo_hq5',
  '5F 行政办公层', 'WATER', 'AREA', 0.500000, 75.00, 315.00,
  TIMESTAMP '2026-12-01 09:00:00'),
 ('alloc_demo_004', 'tnt_demo', '2026-11', 'bld_demo_hq', '上海总部大厦', 'flr_demo_hq6',
  '6F 研发办公层', 'WATER', 'AREA', 0.500000, 75.00, 315.00,
  TIMESTAMP '2026-12-01 09:00:00'),
 ('alloc_demo_005', 'tnt_demo', '2026-11', 'bld_demo_rd', '上海研发中心大楼', 'flr_demo_rd3',
  '3F 研发中心', 'ELECTRICITY', 'AREA', 1.000000, 5200.00, 4420.00,
  TIMESTAMP '2026-12-01 09:00:00');

-- ---------------------------------------------------------------- 物业工单（tnt_demo）

INSERT INTO eam_facility_work_order (id, tenant_id, order_no, order_type, title, description,
                                     building_id, floor_id, room_id, location_text, priority,
                                     status, reporter_id, reporter_name, assignee_id,
                                     assignee_name, vendor, submitted_at, accepted_at,
                                     started_at, completed_at, closed_at, cost, rating, resolution,
                                     cancel_reason, remark, created_at, updated_at)
VALUES
 ('wo_demo_001', 'tnt_demo', 'WO-2026-0001', 'REPAIR', '5F 大会议室投影仪无信号',
  '会前调试发现投影仪无法识别 HDMI 信号，影响 9 点经营分析会。', 'bld_demo_hq',
  'flr_demo_hq5', 'room_demo_hq501', '5F 大会议室', 'URGENT', 'SUBMITTED', 'u_wangwu', '王五',
  NULL, NULL, NULL, TIMESTAMP '2026-12-19 08:40:00', NULL, NULL, NULL, NULL, NULL, NULL, NULL,
  NULL, '需在 09:00 前处理', TIMESTAMP '2026-12-19 08:40:00', TIMESTAMP '2026-12-19 08:40:00'),
 ('wo_demo_002', 'tnt_demo', 'WO-2026-0002', 'CLEANING', '6F 研发区深度保洁',
  '季度深度保洁，含地毯、玻璃隔断与工位除尘。', 'bld_demo_hq', 'flr_demo_hq6',
  'room_demo_hq601', '6F 研发办公区', 'NORMAL', 'ACCEPTED', 'u_zhangsan', '张三', 'p_clean_01',
  '保洁班组', '丰麟物业', TIMESTAMP '2026-12-18 16:20:00', TIMESTAMP '2026-12-19 08:00:00',
  NULL, NULL, NULL, NULL, NULL, NULL, NULL, '周末施工，避免影响办公',
  TIMESTAMP '2026-12-18 16:20:00', TIMESTAMP '2026-12-19 08:00:00'),
 ('wo_demo_003', 'tnt_demo', 'WO-2026-0003', 'SECURITY', '夜间巡更异常处置',
  '22:10 巡更发现 5F 东侧消防通道门未闭合，已现场闭合并登记。', 'bld_demo_hq',
  'flr_demo_hq5', NULL, '5F 东侧消防通道', 'HIGH', 'CLOSED', 'p_security_01', '安保值班员',
  'p_security_02', '安保领班', '丰麟物业', TIMESTAMP '2026-12-17 22:15:00',
  TIMESTAMP '2026-12-17 22:20:00', TIMESTAMP '2026-12-17 22:25:00',
  TIMESTAMP '2026-12-17 22:40:00', TIMESTAMP '2026-12-18 09:00:00', 0.00, 5,
  '现场闭合消防门并完成隐患登记', NULL, NULL,
  TIMESTAMP '2026-12-17 22:15:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('wo_demo_004', 'tnt_demo', 'WO-2026-0004', 'REPAIR', '3F 空调出风异响',
  '研发开敞区西北角空调出风口间歇异响，已报设备班组。', 'bld_demo_rd', 'flr_demo_rd3',
  'room_demo_rd301', '3F 研发开敞区', 'NORMAL', 'IN_PROGRESS', 'u_zhaoliu', '赵六',
  'p_maint_01', '设备班组', '丰麟物业', TIMESTAMP '2026-12-18 10:30:00',
  TIMESTAMP '2026-12-18 11:00:00', TIMESTAMP '2026-12-18 14:00:00', NULL, NULL, NULL, NULL,
  NULL, NULL, '已拆检风机轴承，待备件到货',
  TIMESTAMP '2026-12-18 10:30:00', TIMESTAMP '2026-12-18 14:00:00'),
 ('wo_demo_005', 'tnt_demo', 'WO-2026-0005', 'CLEANING', '深圳 8F 地毯清洗',
  '华南办公区地毯清洗与异味处理。', 'bld_demo_sz', 'flr_demo_sz8', 'room_demo_sz801',
  '深圳 8F 办公区', 'LOW', 'COMPLETED', 'u_chenshi', '陈十', 'p_clean_02', '保洁二组',
  '丰麟物业', TIMESTAMP '2026-12-16 09:00:00', TIMESTAMP '2026-12-16 09:30:00',
  TIMESTAMP '2026-12-16 13:00:00', TIMESTAMP '2026-12-16 17:30:00', NULL, 800.00, NULL,
  '已完成清洗并通风', NULL, NULL,
  TIMESTAMP '2026-12-16 09:00:00', TIMESTAMP '2026-12-16 17:30:00');

-- ---------------------------------------------------------------- 第二租户（tnt_second）最小数据集

INSERT INTO eam_building (id, tenant_id, code, name, address, manager, area_sqm, status, remark,
                          created_at, updated_at)
VALUES ('bld_second_mfg', 'tnt_second', 'BLD-MFG', '制造基地综合楼', '苏州市工业园区星湖街 66 号',
        '李四', 5200.00, 'ACTIVE', '生产与办公一体',
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_floor (id, tenant_id, building_id, code, name, floor_no, area_sqm, status, remark,
                       created_at, updated_at)
VALUES ('flr_second_1', 'tnt_second', 'bld_second_mfg', 'F1', '1F 生产办公层', 1, 5200.00,
        'ACTIVE', '制造基地一层', TIMESTAMP '2026-01-01 00:00:00',
        TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_room (id, tenant_id, building_id, floor_id, code, name, room_type, area_sqm,
                      capacity, status, remark, created_at, updated_at)
VALUES ('room_second_101', 'tnt_second', 'bld_second_mfg', 'flr_second_1', 'RM-MFG-101',
        '综合办公区', 'OFFICE', 400.00, 40, 'ACTIVE', NULL,
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_workstation (id, tenant_id, building_id, floor_id, room_id, code, zone_name,
                             seat_type, status, occupant_id, occupant_name, department_id,
                             department_name, assigned_at, remark, created_at, updated_at)
VALUES
 ('ws_second_101', 'tnt_second', 'bld_second_mfg', 'flr_second_1', 'room_second_101',
  'WS-MFG-101', '生产办公区', 'FIXED', 'OCCUPIED', 'u_lisi', '李四', 'dept_second_prod',
  '生产部', TIMESTAMP '2026-02-01 09:00:00', NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-02-01 09:00:00'),
 ('ws_second_102', 'tnt_second', 'bld_second_mfg', 'flr_second_1', 'room_second_101',
  'WS-MFG-102', '生产办公区', 'FLEX', 'VACANT', NULL, NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_meeting_room (id, tenant_id, building_id, floor_id, room_id, code, name, capacity,
                              equipment, open_time, close_time, min_duration_minutes,
                              max_duration_minutes, advance_days, allow_weekend, status, remark,
                              created_at, updated_at)
VALUES ('mr_second_101', 'tnt_second', 'bld_second_mfg', 'flr_second_1', 'room_second_101',
        'MR-MFG-101', '制造基地会议室', 16, '投影 / 白板', TIME '09:00:00', TIME '18:00:00',
        30, 180, 14, TRUE, 'ACTIVE', NULL,
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_access_rule (id, tenant_id, subject_type, subject_id, subject_name, building_id,
                             floor_id, zone_name, valid_from, valid_to, time_start, time_end,
                             status, remark, created_at, updated_at)
VALUES ('rule_second_001', 'tnt_second', 'EMPLOYEE', 'u_lisi', '李四', 'bld_second_mfg',
        'flr_second_1', NULL, DATE '2026-01-01', DATE '2027-12-31', NULL, NULL, 'ACTIVE', NULL,
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_visitor (id, tenant_id, visit_no, visitor_name, visitor_phone, visitor_company,
                         host_id, host_name, host_department, purpose, building_id, floor_id,
                         room_id, scheduled_start, scheduled_end, status, badge_no,
                         checked_in_at, checked_out_at, event_id, remark, created_at, updated_at)
VALUES ('vis_second_001', 'tnt_second', 'VS-2026-0001', '吴敏', '13900002001', '苏州精密机械有限公司',
        'u_lisi', '李四', '生产部', '设备验收', 'bld_second_mfg', 'flr_second_1',
        'room_second_101', TIMESTAMP '2026-12-20 09:00:00', TIMESTAMP '2026-12-20 11:00:00',
        'PENDING', NULL, NULL, NULL, NULL, '待审核',
        TIMESTAMP '2026-12-19 08:00:00', TIMESTAMP '2026-12-19 08:00:00');

INSERT INTO eam_energy_meter (id, tenant_id, meter_no, name, meter_type, building_id, floor_id,
                              unit, unit_price, status, remark, created_at, updated_at)
VALUES ('mtr_second_elec', 'tnt_second', 'MET-MFG-ELEC', '制造基地用电总表', 'ELECTRICITY',
        'bld_second_mfg', NULL, 'kWh', 0.7800, 'ACTIVE', NULL,
        TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO eam_energy_reading (id, tenant_id, meter_id, meter_no, period_no, reading_date,
                                previous_reading, current_reading, usage_amount, unit, reader,
                                remark, created_at)
VALUES ('read_second_001', 'tnt_second', 'mtr_second_elec', 'MET-MFG-ELEC', '2026-12',
        DATE '2026-12-19', 20000.00, 21800.00, 1800.00, 'kWh', '厂务抄表员', NULL,
        TIMESTAMP '2026-12-19 09:00:00');

INSERT INTO eam_facility_work_order (id, tenant_id, order_no, order_type, title, description,
                                     building_id, floor_id, room_id, location_text, priority,
                                     status, reporter_id, reporter_name, assignee_id,
                                     assignee_name, vendor, submitted_at, accepted_at,
                                     started_at, completed_at, closed_at, cost, rating, resolution,
                                     cancel_reason, remark, created_at, updated_at)
VALUES ('wo_second_001', 'tnt_second', 'WO-2026-0001', 'REPAIR', '车间照明回路跳闸',
        '一层东侧照明回路间歇跳闸，影响夜间生产。', 'bld_second_mfg', 'flr_second_1',
        'room_second_101', '1F 东侧车间', 'HIGH', 'SUBMITTED', 'u_lisi', '李四', NULL, NULL,
        NULL, TIMESTAMP '2026-12-19 07:30:00', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL,
        NULL, TIMESTAMP '2026-12-19 07:30:00', TIMESTAMP '2026-12-19 07:30:00');
