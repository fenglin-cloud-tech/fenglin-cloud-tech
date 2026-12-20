-- 教育退费审批独立权限点（P46 缺口补齐）。
-- 背景：退费审批此前只复用 fin:education:refund，与「确认退回 / 重试 / 红冲」共用一个权限点，
-- 无法把「审批」与「资金操作」分离，也不符合前端 edu:*refund* 权限命名前缀。
-- 本次新增 edu:tuition:refund:approve，由 TuitionController#approveRefund 以「任一命中」方式接受，
-- 旧权限点保留兼容，已授权租户无需重新配置。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'edu:tuition:refund:approve'),
 ('TENANT_ADMIN', 'edu:tuition:refund:approve'),
 ('FINANCE_MANAGER', 'edu:tuition:refund:approve'),
 ('FINANCE_ACCOUNTANT', 'edu:tuition:refund:approve');
