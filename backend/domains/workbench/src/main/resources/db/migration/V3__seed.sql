-- 工作台演示种子数据：与费用域 V2__seed.sql 的报销单保持一致，便于本地联调与冒烟测试。
-- 应用清单：9 个已订阅（费用报销可启动 + 8 个占位）+ 3 个未开通（资产/营销/质量）。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability, entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, a.brand, a.domain, a.description, a.availability, a.entry_path, a.sort_order,
       TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-exp' AS app_id, '丰麟云财务·费用报销' AS name, '丰麟云财务' AS brand, 'EXP' AS domain,
           '报销申请、借款、预算占用与审批' AS description, 'READY' AS availability,
           '/apps/expense' AS entry_path, 10 AS sort_order
    UNION ALL SELECT 'fl-hcm', '丰麟云人力', '丰麟云人力', 'HCM', '组织、员工、薪酬、考勤与绩效', 'PLANNED', NULL, 20
    UNION ALL SELECT 'fl-fin', '丰麟云财务', '丰麟云财务', 'FIN', '总账、应收应付、资金与财务报表', 'PLANNED', NULL, 30
    UNION ALL SELECT 'fl-scm', '丰麟云供应链', '丰麟云供应链', 'SCM', '采购、库存、物流与供应商协同', 'PLANNED', NULL, 40
    UNION ALL SELECT 'fl-crm', '丰麟云客户', '丰麟云客户', 'CRM', '线索、商机、客户与服务工单', 'PLANNED', NULL, 50
    UNION ALL SELECT 'fl-prj', '丰麟云项目', '丰麟云项目', 'PRJ', '项目立项、计划、工时与交付管理', 'PLANNED', NULL, 60
    UNION ALL SELECT 'fl-oa', '丰麟云协同', '丰麟云协同', 'OA', '公文、会议、待办与知识库', 'PLANNED', NULL, 70
    UNION ALL SELECT 'fl-ctr', '丰麟云合同', '丰麟云合同', 'CTR', '合同起草、会签、用印与履约跟踪', 'PLANNED', NULL, 80
    UNION ALL SELECT 'fl-bi', '丰麟云数据', '丰麟云数据', 'BIA', '自助分析、指标看板与订阅', 'PLANNED', NULL, 90
    UNION ALL SELECT 'fl-asset', '丰麟云资产', '丰麟云资产', 'AST', '固定资产台账、折旧与盘点', 'PLANNED', NULL, 100
    UNION ALL SELECT 'fl-mkt', '丰麟云营销', '丰麟云营销', 'MKT', '市场活动、线索培育与投放分析', 'PLANNED', NULL, 110
    UNION ALL SELECT 'fl-qms', '丰麟云质量', '丰麟云质量', 'QMS', '质量检验、不合格品与质量追溯', 'PLANNED', NULL, 120
) a;

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at, last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-01 00:00:00', a.last_used_at
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-exp' AS app_id, TIMESTAMP '2026-12-17 00:40:00' AS last_used_at
    UNION ALL SELECT 'fl-hcm', NULL
    UNION ALL SELECT 'fl-fin', NULL
    UNION ALL SELECT 'fl-scm', NULL
    UNION ALL SELECT 'fl-crm', NULL
    UNION ALL SELECT 'fl-prj', NULL
    UNION ALL SELECT 'fl-oa', NULL
    UNION ALL SELECT 'fl-ctr', NULL
    UNION ALL SELECT 'fl-bi', NULL
) a;

INSERT INTO wb_todo (id, tenant_id, type, title, status, priority, unread, source_app_id, source_app_name,
                     applicant, amount, currency, business_id, business_no, category, submitted_at, due_at,
                     summary, resolved_at, resolution_action, resolution_operator, resolution_comment,
                     created_at, updated_at) VALUES
 ('td_exp_exp_demo_001', 'tnt_demo', 'EXPENSE_APPROVAL', '报销单 EXP202612010001 待审批', 'PENDING', 'HIGH', TRUE,
  'fl-exp', '丰麟云财务·费用报销', '张三', 1280.5000, 'CNY', 'exp_demo_001', 'EXP202612010001', 'TRAVEL',
  TIMESTAMP '2026-12-01 09:12:00', TIMESTAMP '2026-12-03 09:12:00',
  '华东区域客户拜访差旅费用，含往返高铁与两晚住宿', NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-01 09:12:00', TIMESTAMP '2026-12-01 09:12:00'),
 ('td_sys_demo_001', 'tnt_demo', 'SYSTEM_TASK', '完成季度信息安全自查', 'PENDING', 'MEDIUM', TRUE,
  'fl-oa', '丰麟云协同', '安全合规部', NULL, NULL, NULL, NULL, 'SECURITY',
  TIMESTAMP '2026-12-16 10:00:00', TIMESTAMP '2026-12-20 18:00:00',
  '按等保三级要求完成终端与账号安全自查，并在协同应用提交自查结果', NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-16 10:00:00', TIMESTAMP '2026-12-16 10:00:00'),
 ('td_sys_demo_002', 'tnt_demo', 'SYSTEM_TASK', '更新个人联系方式', 'APPROVED', 'LOW', FALSE,
  'fl-hcm', '丰麟云人力', '人力资源部', NULL, NULL, NULL, NULL, 'PROFILE',
  TIMESTAMP '2026-12-10 09:00:00', NULL,
  '员工自助更新手机号与紧急联系人，已由本人确认', TIMESTAMP '2026-12-11 11:20:00', 'APPROVED', '张三', '已更新',
  TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-11 11:20:00'),
 ('td_exp_exp_second_001', 'tnt_second', 'EXPENSE_APPROVAL', '报销单 EXP202612040005 待审批', 'PENDING', 'HIGH', TRUE,
  'fl-exp', '丰麟云财务·费用报销', '李四', 2400.0000, 'CNY', 'exp_second_001', 'EXP202612040005', 'TRAVEL',
  TIMESTAMP '2026-12-04 08:20:00', TIMESTAMP '2026-12-06 08:20:00',
  '制造基地供应商现场审核差旅费用', NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-04 08:20:00', TIMESTAMP '2026-12-04 08:20:00'),
 ('td_sys_second_001', 'tnt_second', 'SYSTEM_TASK', '确认年度培训计划', 'PENDING', 'LOW', TRUE,
  'fl-hcm', '丰麟云人力', '人力资源部', NULL, NULL, NULL, NULL, 'TRAINING',
  TIMESTAMP '2026-12-12 14:00:00', TIMESTAMP '2026-12-25 18:00:00',
  '确认 2027 年度培训计划并反馈参训名单', NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-12 14:00:00', TIMESTAMP '2026-12-12 14:00:00');

INSERT INTO wb_message (id, tenant_id, category, title, body, level, is_read, link, created_at, updated_at) VALUES
 ('msg_demo_001', 'tnt_demo', 'APPROVAL', '新的费用报销待审批',
  '张三 提交报销单 EXP202612010001，金额 1,280.50 元，请及时处理。', 'HIGH', FALSE,
  '/workbench/todos', TIMESTAMP '2026-12-01 09:12:00', TIMESTAMP '2026-12-01 09:12:00'),
 ('msg_demo_002', 'tnt_demo', 'SYSTEM', '系统维护通知',
  '平台将于 12 月 20 日 02:00-04:00 进行数据库例行维护，期间审批流可能延迟。', 'NORMAL', FALSE,
  '/workbench/messages', TIMESTAMP '2026-12-15 08:00:00', TIMESTAMP '2026-12-15 08:00:00'),
 ('msg_demo_003', 'tnt_demo', 'ANNOUNCEMENT', '丰麟云枢 P1 版本发布',
  '统一待办、消息中心与应用中心已接入中台真实数据，欢迎体验并反馈。', 'NORMAL', TRUE,
  '/workbench/apps', TIMESTAMP '2026-12-14 10:30:00', TIMESTAMP '2026-12-14 10:30:00'),
 ('msg_demo_004', 'tnt_demo', 'SECURITY', '检测到新设备登录',
  '您的账号于 12 月 16 日在上海登录，如非本人操作请立即修改密码。', 'HIGH', FALSE,
  '/workbench/messages', TIMESTAMP '2026-12-16 21:05:00', TIMESTAMP '2026-12-16 21:05:00'),
 ('msg_second_001', 'tnt_second', 'APPROVAL', '新的费用报销待审批',
  '李四 提交报销单 EXP202612040005，金额 2,400.00 元，请及时处理。', 'NORMAL', FALSE,
  '/workbench/todos', TIMESTAMP '2026-12-04 08:20:00', TIMESTAMP '2026-12-04 08:20:00'),
 ('msg_second_002', 'tnt_second', 'ANNOUNCEMENT', '制造基地数据迁移完成',
  '制造示范租户的历史费用数据已完成迁移，可在工作台继续办理。', 'NORMAL', TRUE,
  '/workbench/messages', TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00');

INSERT INTO wb_activity (id, tenant_id, app_id, app_name, actor, action, object_id, occurred_at) VALUES
 ('act_demo_001', 'tnt_demo', 'fl-exp', '丰麟云财务·费用报销', '张三', '提交报销单 EXP202612010001',
  'EXP202612010001', TIMESTAMP '2026-12-01 09:12:00'),
 ('act_demo_002', 'tnt_demo', 'fl-hcm', '丰麟云人力', '人力资源部', '更新员工档案与组织信息',
  'EMP-2026-018', TIMESTAMP '2026-12-16 05:22:00'),
 ('act_demo_003', 'tnt_demo', 'fl-oa', '丰麟云协同', '安全合规部', '发起季度信息安全自查任务',
  'SEC-2026-Q4', TIMESTAMP '2026-12-16 10:00:00'),
 ('act_second_001', 'tnt_second', 'fl-exp', '丰麟云财务·费用报销', '李四', '提交报销单 EXP202612040005',
  'EXP202612040005', TIMESTAMP '2026-12-04 08:20:00');
