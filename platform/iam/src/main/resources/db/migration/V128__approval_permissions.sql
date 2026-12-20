-- 审批人权限点补齐（跨端审批回写链路 E2–E4）。
-- FINANCE_MANAGER / HR_MANAGER 是费用与人事审批流按组织解析出的审批角色，
-- 但此前只授予了 workbench:read，缺少 workbench:todo:approve，
-- 导致审批人打开待办中心可以看见待办却无法通过/驳回（FL100403）。
INSERT INTO role_permission (role, permission) VALUES
 ('FINANCE_MANAGER', 'workbench:todo:approve'),
 ('FINANCE_MANAGER', 'expense.report.read'),
 ('HR_MANAGER', 'workbench:todo:approve');
