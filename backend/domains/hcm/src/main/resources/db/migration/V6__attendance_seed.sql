-- 考勤与排班演示种子：3 个班次、2 个排班模板、10 名员工 2026-12 工作日排班、
-- 5 类假期与额度、当月打卡/请假/加班样例，以及第二租户对照数据用于隔离验证。

INSERT INTO att_shift (id, tenant_id, code, name, start_time, end_time, break_minutes,
                       flex_minutes, late_grace_minutes, early_grace_minutes, status,
                       created_at, updated_at) VALUES
 ('shift_std',   'tnt_demo', 'STD',   '标准班', TIME '09:00:00', TIME '18:00:00', 60, 0, 10, 5,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('shift_early', 'tnt_demo', 'EARLY', '早班',   TIME '08:00:00', TIME '17:00:00', 60, 15, 5, 5,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('shift_flex',  'tnt_demo', 'FLEX',  '弹性班', TIME '10:00:00', TIME '19:00:00', 60, 60, 5, 5,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('shift_second_std', 'tnt_second', 'STD', '标准班', TIME '08:30:00', TIME '17:30:00', 60, 0, 10, 5,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO att_schedule_template (id, tenant_id, code, name, shift_id, workdays, status,
                                   created_at, updated_at) VALUES
 ('sched_tpl_std',  'tnt_demo', 'TPL-STD',  '标准五天工作制', 'shift_std',  '1,2,3,4,5',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('sched_tpl_flex', 'tnt_demo', 'TPL-FLEX', '弹性工作制',     'shift_flex', '1,2,3,4,5',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('sched_tpl_second', 'tnt_second', 'TPL-STD', '制造标准班', 'shift_second_std', '1,2,3,4,5',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO att_schedule (id, tenant_id, employee_id, shift_id, schedule_date, source,
                          template_id, department_id, status, created_at, updated_at)
SELECT 'sch_' || e.id || '_' || d.tag, e.tenant_id, e.id, c.shift_id, d.d, 'TEMPLATE',
       c.template_id, e.department_id, 'ACTIVE',
       TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'
FROM (
    SELECT DATE '2026-12-01' AS d, '20261201' AS tag UNION ALL
    SELECT DATE '2026-12-02', '20261202' UNION ALL
    SELECT DATE '2026-12-03', '20261203' UNION ALL
    SELECT DATE '2026-12-04', '20261204' UNION ALL
    SELECT DATE '2026-12-07', '20261207' UNION ALL
    SELECT DATE '2026-12-08', '20261208' UNION ALL
    SELECT DATE '2026-12-09', '20261209' UNION ALL
    SELECT DATE '2026-12-10', '20261210' UNION ALL
    SELECT DATE '2026-12-11', '20261211' UNION ALL
    SELECT DATE '2026-12-14', '20261214' UNION ALL
    SELECT DATE '2026-12-15', '20261215' UNION ALL
    SELECT DATE '2026-12-16', '20261216' UNION ALL
    SELECT DATE '2026-12-17', '20261217' UNION ALL
    SELECT DATE '2026-12-18', '20261218' UNION ALL
    SELECT DATE '2026-12-21', '20261221' UNION ALL
    SELECT DATE '2026-12-22', '20261222' UNION ALL
    SELECT DATE '2026-12-23', '20261223' UNION ALL
    SELECT DATE '2026-12-24', '20261224' UNION ALL
    SELECT DATE '2026-12-25', '20261225' UNION ALL
    SELECT DATE '2026-12-28', '20261228' UNION ALL
    SELECT DATE '2026-12-29', '20261229' UNION ALL
    SELECT DATE '2026-12-30', '20261230' UNION ALL
    SELECT DATE '2026-12-31', '20261231'
) d
CROSS JOIN (
    SELECT 'tnt_demo' AS tenant_id, 'shift_std' AS shift_id, 'sched_tpl_std' AS template_id UNION ALL
    SELECT 'tnt_second', 'shift_second_std', 'sched_tpl_second'
) c
JOIN hcm_employee e ON e.tenant_id = c.tenant_id AND e.status <> 'LEFT';

INSERT INTO att_leave_type (id, tenant_id, code, name, paid, annual_quota, unit,
                            requires_balance, status, created_at, updated_at) VALUES
 ('lt_demo_annual',    'tnt_demo', 'ANNUAL',    '年假', TRUE,  10.00, 'DAY', TRUE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_demo_comp',      'tnt_demo', 'COMP',      '调休', TRUE,   0.00, 'DAY', TRUE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_demo_sick',      'tnt_demo', 'SICK',      '病假', TRUE,  10.00, 'DAY', FALSE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_demo_personal',  'tnt_demo', 'PERSONAL',  '事假', FALSE,  0.00, 'DAY', FALSE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_demo_marriage',  'tnt_demo', 'MARRIAGE',  '婚假', TRUE,   3.00, 'DAY', TRUE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_second_annual',  'tnt_second', 'ANNUAL',  '年假', TRUE,  10.00, 'DAY', TRUE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_second_comp',    'tnt_second', 'COMP',    '调休', TRUE,   0.00, 'DAY', TRUE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_second_sick',    'tnt_second', 'SICK',    '病假', TRUE,  10.00, 'DAY', FALSE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_second_personal','tnt_second', 'PERSONAL','事假', FALSE,  0.00, 'DAY', FALSE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('lt_second_marriage','tnt_second', 'MARRIAGE','婚假', TRUE,   3.00, 'DAY', TRUE,
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO att_leave_balance (tenant_id, employee_id, leave_type_id, leave_year, granted_days,
                               used_days, created_at, updated_at) VALUES
 ('tnt_demo', 'emp_demo_001', 'lt_demo_annual', 2026, 10.00, 2.00,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_demo', 'emp_demo_001', 'lt_demo_comp',   2026,  0.50, 0.00,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_demo', 'emp_demo_002', 'lt_demo_annual', 2026, 10.00, 0.00,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_demo', 'emp_demo_003', 'lt_demo_annual', 2026, 10.00, 0.00,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_demo', 'emp_demo_006', 'lt_demo_annual', 2026, 10.00, 0.00,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_demo', 'emp_demo_009', 'lt_demo_annual', 2026, 10.00, 0.00,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_second', 'emp_second_001', 'lt_second_annual', 2026, 10.00, 2.00,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO att_leave_request (id, tenant_id, employee_id, leave_type_id, start_date, end_date,
                               days, reason, status, approver_employee_id, approver_iam_user_id,
                               approver_name, approver_source, approved_at, comment, created_at,
                               updated_at) VALUES
 ('lv_demo_001', 'tnt_demo', 'emp_demo_001', 'lt_demo_annual', DATE '2026-12-10',
  DATE '2026-12-11', 2.00, '家中有事，申请年假两天', 'APPROVED', 'emp_demo_004', NULL, '李雷',
  'MANAGER', TIMESTAMP '2026-12-08 10:00:00', '同意', TIMESTAMP '2026-12-07 09:00:00',
  TIMESTAMP '2026-12-08 10:00:00'),
 ('lv_demo_002', 'tnt_demo', 'emp_demo_006', 'lt_demo_annual', DATE '2026-12-21',
  DATE '2026-12-22', 2.00, '陪家人体检', 'PENDING', 'emp_demo_003', 'u_hrmanager', '王强',
  'MANAGER', NULL, NULL, TIMESTAMP '2026-12-16 14:00:00', TIMESTAMP '2026-12-16 14:00:00'),
 ('lv_demo_003', 'tnt_demo', 'emp_demo_009', 'lt_demo_personal', DATE '2026-12-18',
  DATE '2026-12-18', 1.00, '办理个人证件', 'APPROVED', 'emp_demo_004', NULL, '李雷',
  'MANAGER', TIMESTAMP '2026-12-15 16:00:00', '同意', TIMESTAMP '2026-12-15 11:00:00',
  TIMESTAMP '2026-12-15 16:00:00'),
 ('lv_second_001', 'tnt_second', 'emp_second_001', 'lt_second_annual', DATE '2026-12-14',
  DATE '2026-12-15', 2.00, '制造基地年假', 'APPROVED', NULL, NULL, 'HR 管理员', 'HR',
  TIMESTAMP '2026-12-10 09:00:00', '同意', TIMESTAMP '2026-12-09 09:00:00',
  TIMESTAMP '2026-12-10 09:00:00');

INSERT INTO att_overtime_request (id, tenant_id, employee_id, overtime_date, start_time, end_time,
                                  hours, overtime_type, reason, status, comp_time_days,
                                  approver_employee_id, approver_iam_user_id, approver_name,
                                  approver_source, approved_at, comment, created_at, updated_at) VALUES
 ('ot_demo_001', 'tnt_demo', 'emp_demo_001', DATE '2026-12-12', TIME '10:00:00', TIME '14:00:00',
  4.00, 'WEEKEND', '版本发布值守', 'APPROVED', 0.50, 'emp_demo_004', NULL, '李雷', 'MANAGER',
  TIMESTAMP '2026-12-11 18:00:00', '同意，可调休半天', TIMESTAMP '2026-12-10 17:00:00',
  TIMESTAMP '2026-12-11 18:00:00'),
 ('ot_demo_002', 'tnt_demo', 'emp_demo_006', DATE '2026-12-19', TIME '09:00:00', TIME '12:00:00',
  3.00, 'WEEKEND', '年度招聘复盘支持', 'PENDING', 0.38, 'emp_demo_003', 'u_hrmanager', '王强',
  'MANAGER', NULL, NULL, TIMESTAMP '2026-12-16 15:00:00', TIMESTAMP '2026-12-16 15:00:00'),
 ('ot_second_001', 'tnt_second', 'emp_second_001', DATE '2026-12-13', TIME '08:00:00',
  TIME '12:00:00', 4.00, 'WEEKEND', '产线检修', 'APPROVED', 0.50, NULL, NULL, 'HR 管理员', 'HR',
  TIMESTAMP '2026-12-12 12:00:00', '同意', TIMESTAMP '2026-12-11 18:00:00',
  TIMESTAMP '2026-12-12 12:00:00');

INSERT INTO att_clock_record (id, tenant_id, employee_id, work_date, clock_type, clock_time,
                              source, status, late_minutes, early_minutes, ip, wifi_ssid,
                              latitude, longitude, device, idempotency_key, remark, created_at) VALUES
 ('clk_demo_001', 'tnt_demo', 'emp_demo_001', DATE '2026-12-15', 'IN', TIMESTAMP '2026-12-15 08:56:00',
  'MOBILE', 'NORMAL', 0, 0, '10.20.1.11', 'FL-OFFICE', 31.230416, 121.473701, 'iPhone 15',
  'seed-clk-demo-001', NULL, TIMESTAMP '2026-12-15 08:56:00'),
 ('clk_demo_002', 'tnt_demo', 'emp_demo_001', DATE '2026-12-15', 'OUT', TIMESTAMP '2026-12-15 18:03:00',
  'WEB', 'NORMAL', 0, 0, '10.20.1.11', 'FL-OFFICE', NULL, NULL, '办公电脑',
  'seed-clk-demo-002', NULL, TIMESTAMP '2026-12-15 18:03:00'),
 ('clk_demo_003', 'tnt_demo', 'emp_demo_001', DATE '2026-12-16', 'IN', TIMESTAMP '2026-12-16 09:12:00',
  'MOBILE', 'LATE', 2, 0, '10.20.1.11', 'FL-OFFICE', 31.230416, 121.473701, 'iPhone 15',
  'seed-clk-demo-003', '地铁延误', TIMESTAMP '2026-12-16 09:12:00'),
 ('clk_demo_004', 'tnt_demo', 'emp_demo_001', DATE '2026-12-16', 'OUT', TIMESTAMP '2026-12-16 18:05:00',
  'WEB', 'NORMAL', 0, 0, '10.20.1.11', 'FL-OFFICE', NULL, NULL, '办公电脑',
  'seed-clk-demo-004', NULL, TIMESTAMP '2026-12-16 18:05:00'),
 ('clk_demo_005', 'tnt_demo', 'emp_demo_001', DATE '2026-12-17', 'IN', TIMESTAMP '2026-12-17 09:05:00',
  'MOBILE', 'NORMAL', 0, 0, '10.20.1.11', 'FL-OFFICE', 31.230416, 121.473701, 'iPhone 15',
  'seed-clk-demo-005', NULL, TIMESTAMP '2026-12-17 09:05:00'),
 ('clk_demo_006', 'tnt_demo', 'emp_demo_009', DATE '2026-12-16', 'IN', TIMESTAMP '2026-12-16 09:20:00',
  'WEB', 'LATE', 10, 0, '10.20.1.21', 'FL-OFFICE', NULL, NULL, '办公电脑',
  'seed-clk-demo-006', NULL, TIMESTAMP '2026-12-16 09:20:00'),
 ('clk_demo_007', 'tnt_demo', 'emp_demo_009', DATE '2026-12-16', 'OUT', TIMESTAMP '2026-12-16 17:40:00',
  'WEB', 'EARLY_LEAVE', 0, 15, '10.20.1.21', 'FL-OFFICE', NULL, NULL, '办公电脑',
  'seed-clk-demo-007', NULL, TIMESTAMP '2026-12-16 17:40:00'),
 ('clk_demo_008', 'tnt_demo', 'emp_demo_006', DATE '2026-12-16', 'IN', TIMESTAMP '2026-12-16 08:58:00',
  'MOBILE', 'NORMAL', 0, 0, '10.20.1.31', 'FL-OFFICE', 31.230416, 121.473701, 'Android',
  'seed-clk-demo-008', NULL, TIMESTAMP '2026-12-16 08:58:00'),
 ('clk_demo_009', 'tnt_demo', 'emp_demo_006', DATE '2026-12-16', 'OUT', TIMESTAMP '2026-12-16 18:01:00',
  'MOBILE', 'NORMAL', 0, 0, '10.20.1.31', 'FL-OFFICE', NULL, NULL, 'Android',
  'seed-clk-demo-009', NULL, TIMESTAMP '2026-12-16 18:01:00'),
 ('clk_demo_010', 'tnt_demo', 'emp_demo_002', DATE '2026-12-16', 'IN', TIMESTAMP '2026-12-16 09:00:00',
  'WEB', 'NORMAL', 0, 0, '10.20.1.41', 'FL-OFFICE', NULL, NULL, '办公电脑',
  'seed-clk-demo-010', NULL, TIMESTAMP '2026-12-16 09:00:00'),
 ('clk_demo_011', 'tnt_demo', 'emp_demo_002', DATE '2026-12-16', 'OUT', TIMESTAMP '2026-12-16 19:30:00',
  'WEB', 'NORMAL', 0, 0, '10.20.1.41', 'FL-OFFICE', NULL, NULL, '办公电脑',
  'seed-clk-demo-011', NULL, TIMESTAMP '2026-12-16 19:30:00'),
 ('clk_second_001', 'tnt_second', 'emp_second_001', DATE '2026-12-16', 'IN',
  TIMESTAMP '2026-12-16 08:30:00', 'MOBILE', 'NORMAL', 0, 0, '10.30.1.11', 'MFG-OFFICE',
  31.230416, 121.473701, 'Android', 'seed-clk-second-001', NULL,
  TIMESTAMP '2026-12-16 08:30:00'),
 ('clk_second_002', 'tnt_second', 'emp_second_001', DATE '2026-12-16', 'OUT',
  TIMESTAMP '2026-12-16 17:35:00', 'MOBILE', 'NORMAL', 0, 0, '10.30.1.11', 'MFG-OFFICE',
  NULL, NULL, 'Android', 'seed-clk-second-002', NULL, TIMESTAMP '2026-12-16 17:35:00');

INSERT INTO att_exception (id, tenant_id, employee_id, work_date, exception_type, detail, status,
                           appeal_reason, appealed_at, resolved_by, resolved_at, resolution,
                           created_at, updated_at) VALUES
 ('ex_demo_001', 'tnt_demo', 'emp_demo_001', DATE '2026-12-16', 'LATE', '迟到 2 分钟', 'OPEN',
  NULL, NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-16 09:12:00', TIMESTAMP '2026-12-16 09:12:00'),
 ('ex_demo_002', 'tnt_demo', 'emp_demo_009', DATE '2026-12-16', 'LATE', '迟到 10 分钟', 'OPEN',
  NULL, NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-16 09:20:00', TIMESTAMP '2026-12-16 09:20:00'),
 ('ex_demo_003', 'tnt_demo', 'emp_demo_009', DATE '2026-12-16', 'EARLY_LEAVE', '早退 15 分钟',
  'OPEN', NULL, NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-16 17:40:00',
  TIMESTAMP '2026-12-16 17:40:00');
