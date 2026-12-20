-- P1 工作台权限点：读聚合数据、审批待办、消息已读、订阅开通应用。
-- 审批动作只授予平台管理员与租户管理员，普通员工可读、可写消息、可申请开通应用。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'workbench:read'),
 ('PLATFORM_ADMIN', 'workbench:todo:approve'),
 ('PLATFORM_ADMIN', 'workbench:message:write'),
 ('PLATFORM_ADMIN', 'workbench:app:subscribe'),
 ('TENANT_ADMIN', 'workbench:read'),
 ('TENANT_ADMIN', 'workbench:todo:approve'),
 ('TENANT_ADMIN', 'workbench:message:write'),
 ('TENANT_ADMIN', 'workbench:app:subscribe'),
 ('EMPLOYEE', 'workbench:read'),
 ('EMPLOYEE', 'workbench:message:write'),
 ('EMPLOYEE', 'workbench:app:subscribe');
