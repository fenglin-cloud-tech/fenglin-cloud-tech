-- 组织人事演示种子数据：2 个法人、6 个部门、4 个岗位、12 名员工、5 条编制与 3 份劳动合同。
-- 演示租户 tnt_demo 含 10 名员工（3 个部门 + 上级集团总部），第二租户 tnt_second 用于跨租户隔离验证。
-- 张三（u_zhangsan）、韩梅梅（u_hradmin）、王强（u_hrmanager）、李四（u_lisi）与 IAM 种子账号绑定。

INSERT INTO hcm_legal_entity (id, tenant_id, name, short_name, credit_code, status, created_at, updated_at) VALUES
 ('le_demo',   'tnt_demo',   '丰麟云创科技有限公司', '丰麟云创', '91310000MA1FL88801', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('le_second', 'tnt_second', '丰麟云创制造有限公司', '丰麟制造', '91310000MA1FL88802', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO hcm_department (id, tenant_id, legal_entity_id, parent_id, name, code, path, level_no,
                            manager_employee_id, status, sort_order, created_at, updated_at) VALUES
 ('dept_demo_hq',  'tnt_demo', 'le_demo', NULL, '集团总部', 'HQ', '/dept_demo_hq/', 1,
  NULL, 'ACTIVE', 10, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dept_demo_rd',  'tnt_demo', 'le_demo', 'dept_demo_hq', '研发中心', 'RD', '/dept_demo_hq/dept_demo_rd/', 2,
  'emp_demo_004', 'ACTIVE', 20, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dept_demo_hr',  'tnt_demo', 'le_demo', 'dept_demo_hq', '人力资源部', 'HR', '/dept_demo_hq/dept_demo_hr/', 2,
  'emp_demo_002', 'ACTIVE', 30, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dept_demo_fin', 'tnt_demo', 'le_demo', 'dept_demo_hq', '财务部', 'FIN', '/dept_demo_hq/dept_demo_fin/', 2,
  'emp_demo_008', 'ACTIVE', 40, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dept_second_hq',   'tnt_second', 'le_second', NULL, '制造基地', 'MFG', '/dept_second_hq/', 1,
  NULL, 'ACTIVE', 10, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dept_second_prod', 'tnt_second', 'le_second', 'dept_second_hq', '生产部', 'PROD', '/dept_second_hq/dept_second_prod/', 2,
  'emp_second_001', 'ACTIVE', 20, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO hcm_position (id, tenant_id, code, name, job_family, job_level, status, created_at, updated_at) VALUES
 ('pos_demo_engineer', 'tnt_demo', 'ENG-P6', '高级后端工程师', 'TECH', 'P6', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('pos_demo_hrbp',     'tnt_demo', 'HRBP-P6', '人力资源业务伙伴', 'HR', 'P6', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('pos_demo_finance',  'tnt_demo', 'FIN-P7', '财务主管', 'FIN', 'P7', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('pos_second_operator', 'tnt_second', 'OPS-P4', '生产操作员', 'OPS', 'P4', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO hcm_employee (id, tenant_id, employee_no, name, gender, mobile, email, id_card_masked, birth_date,
                          legal_entity_id, department_id, position_id, manager_id, employment_type, status,
                          hire_date, probation_months, probation_end_date, regularization_date, leave_date,
                          leave_reason, iam_user_id, iam_username, iam_status, created_at, updated_at) VALUES
 ('emp_demo_001', 'tnt_demo', 'EMP-2024-001', '张三', 'MALE', '13800000001', 'zhangsan@fenglin.demo',
  '310101********1234', DATE '1993-04-18', 'le_demo', 'dept_demo_rd', 'pos_demo_engineer', 'emp_demo_004',
  'FULL_TIME', 'ACTIVE', DATE '2024-03-01', 3, DATE '2024-06-01', DATE '2024-06-01', NULL, NULL,
  'u_zhangsan', 'zhangsan', 'ACTIVE', TIMESTAMP '2024-03-01 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_002', 'tnt_demo', 'EMP-2022-001', '韩梅梅', 'FEMALE', '13800000002', 'hanmeimei@fenglin.demo',
  '310101********2345', DATE '1988-09-02', 'le_demo', 'dept_demo_hr', 'pos_demo_hrbp', NULL,
  'FULL_TIME', 'ACTIVE', DATE '2022-01-10', 3, DATE '2022-04-10', DATE '2022-04-10', NULL, NULL,
  'u_hradmin', 'hradmin', 'ACTIVE', TIMESTAMP '2022-01-10 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_003', 'tnt_demo', 'EMP-2023-002', '王强', 'MALE', '13800000003', 'wangqiang@fenglin.demo',
  '310101********3456', DATE '1990-02-14', 'le_demo', 'dept_demo_hr', 'pos_demo_hrbp', 'emp_demo_002',
  'FULL_TIME', 'ACTIVE', DATE '2023-05-08', 3, DATE '2023-08-08', DATE '2023-08-08', NULL, NULL,
  'u_hrmanager', 'hrmanager', 'ACTIVE', TIMESTAMP '2023-05-08 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_004', 'tnt_demo', 'EMP-2021-001', '李雷', 'MALE', '13800000004', 'lilei@fenglin.demo',
  '310101********4567', DATE '1985-11-30', 'le_demo', 'dept_demo_rd', 'pos_demo_engineer', NULL,
  'FULL_TIME', 'ACTIVE', DATE '2021-07-01', 3, DATE '2021-10-01', DATE '2021-10-01', NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2021-07-01 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_005', 'tnt_demo', 'EMP-2026-001', '刘洋', 'MALE', '13800000005', 'liuyang@fenglin.demo',
  '310101********5678', DATE '1996-06-21', 'le_demo', 'dept_demo_rd', 'pos_demo_engineer', 'emp_demo_004',
  'FULL_TIME', 'PROBATION', DATE '2026-10-01', 3, DATE '2027-01-01', NULL, NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2026-10-01 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_006', 'tnt_demo', 'EMP-2025-001', '赵敏', 'FEMALE', '13800000006', 'zhaomin@fenglin.demo',
  '310101********6789', DATE '1994-12-08', 'le_demo', 'dept_demo_hr', 'pos_demo_hrbp', 'emp_demo_003',
  'FULL_TIME', 'ACTIVE', DATE '2025-02-17', 3, DATE '2025-05-17', DATE '2025-05-17', NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2025-02-17 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_007', 'tnt_demo', 'EMP-2026-002', '陈晨', 'FEMALE', '13800000007', 'chenchen@fenglin.demo',
  '310101********7890', DATE '1992-08-15', 'le_demo', 'dept_demo_fin', 'pos_demo_finance', 'emp_demo_008',
  'FULL_TIME', 'PROBATION', DATE '2026-11-02', 6, DATE '2027-05-02', NULL, NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2026-11-02 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_008', 'tnt_demo', 'EMP-2020-001', '周敏', 'FEMALE', '13800000008', 'zhoumin@fenglin.demo',
  '310101********8901', DATE '1983-03-09', 'le_demo', 'dept_demo_fin', 'pos_demo_finance', NULL,
  'FULL_TIME', 'ACTIVE', DATE '2020-09-01', 3, DATE '2020-12-01', DATE '2020-12-01', NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2020-09-01 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_009', 'tnt_demo', 'EMP-2024-002', '吴磊', 'MALE', '13800000009', 'wulei@fenglin.demo',
  '310101********9012', DATE '1995-01-25', 'le_demo', 'dept_demo_rd', 'pos_demo_engineer', 'emp_demo_004',
  'FULL_TIME', 'ACTIVE', DATE '2024-11-11', 3, DATE '2025-02-11', DATE '2025-02-11', NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2024-11-11 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_demo_010', 'tnt_demo', 'EMP-2026-003', '郑爽', 'FEMALE', '13800000010', 'zhengshuang@fenglin.demo',
  '310101********0123', DATE '1997-07-07', 'le_demo', 'dept_demo_hr', 'pos_demo_hrbp', 'emp_demo_003',
  'FULL_TIME', 'PROBATION', DATE '2026-09-15', 3, DATE '2026-12-15', NULL, NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2026-09-15 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_second_001', 'tnt_second', 'MFG-2023-001', '李四', 'MALE', '13900000001', 'lisi@fenglin.demo',
  '310101********1122', DATE '1991-05-16', 'le_second', 'dept_second_hq', 'pos_second_operator', NULL,
  'FULL_TIME', 'ACTIVE', DATE '2023-06-01', 3, DATE '2023-09-01', DATE '2023-09-01', NULL, NULL,
  'u_lisi', 'lisi', 'ACTIVE', TIMESTAMP '2023-06-01 09:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('emp_second_002', 'tnt_second', 'MFG-2026-001', '孙悦', 'FEMALE', '13900000002', 'sunyue@fenglin.demo',
  '310101********2233', DATE '1998-10-12', 'le_second', 'dept_second_prod', 'pos_second_operator', 'emp_second_001',
  'FULL_TIME', 'PROBATION', DATE '2026-11-20', 3, DATE '2027-02-20', NULL, NULL, NULL,
  NULL, NULL, NULL, TIMESTAMP '2026-11-20 09:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO hcm_headcount (tenant_id, department_id, position_id, planned_count, created_at, updated_at) VALUES
 ('tnt_demo', 'dept_demo_rd', 'pos_demo_engineer', 8, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_demo', 'dept_demo_hr', 'pos_demo_hrbp', 4, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_demo', 'dept_demo_fin', 'pos_demo_finance', 2, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_second', 'dept_second_hq', 'pos_second_operator', 10, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('tnt_second', 'dept_second_prod', 'pos_second_operator', 6, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO hcm_contract (id, tenant_id, employee_id, contract_no, contract_type, start_date, end_date, status,
                          attachment_file_name, attachment_content_type, attachment_size_bytes,
                          attachment_storage_key, created_at, updated_at) VALUES
 ('ctr_demo_001', 'tnt_demo', 'emp_demo_001', 'HT-2024-0001', 'FIXED_TERM', DATE '2024-03-01', DATE '2027-02-28', 'ACTIVE',
  '劳动合同-张三.pdf', 'application/pdf', 245760, 'hcm/attachments/tnt_demo/ctr_demo_001.pdf',
  TIMESTAMP '2024-03-01 09:00:00', TIMESTAMP '2024-03-01 09:00:00'),
 ('ctr_demo_002', 'tnt_demo', 'emp_demo_002', 'HT-2022-0001', 'OPEN_ENDED', DATE '2022-01-10', NULL, 'ACTIVE',
  '劳动合同-韩梅梅.pdf', 'application/pdf', 198400, 'hcm/attachments/tnt_demo/ctr_demo_002.pdf',
  TIMESTAMP '2022-01-10 09:00:00', TIMESTAMP '2022-01-10 09:00:00'),
 ('ctr_demo_003', 'tnt_demo', 'emp_demo_005', 'HT-2026-0005', 'FIXED_TERM', DATE '2026-10-01', DATE '2029-09-30', 'ACTIVE',
  NULL, NULL, NULL, NULL, TIMESTAMP '2026-10-01 09:00:00', TIMESTAMP '2026-10-01 09:00:00');

INSERT INTO hcm_employment_event (id, tenant_id, employee_id, event_type, effective_date,
                                  from_department_id, to_department_id, from_position_id, to_position_id,
                                  from_manager_id, to_manager_id, remark, operator, created_at) VALUES
 ('he_demo_001', 'tnt_demo', 'emp_demo_001', 'ONBOARDED', DATE '2024-03-01', NULL, 'dept_demo_rd',
  NULL, 'pos_demo_engineer', NULL, 'emp_demo_004', '社会招聘入职，试用期 3 个月', '韩梅梅',
  TIMESTAMP '2024-03-01 09:00:00'),
 ('he_demo_002', 'tnt_demo', 'emp_demo_005', 'ONBOARDED', DATE '2026-10-01', NULL, 'dept_demo_rd',
  NULL, 'pos_demo_engineer', NULL, 'emp_demo_004', '校园招聘入职，试用期 3 个月', '韩梅梅',
  TIMESTAMP '2026-10-01 09:00:00');
