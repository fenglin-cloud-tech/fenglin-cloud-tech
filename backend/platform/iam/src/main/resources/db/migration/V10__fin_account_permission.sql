-- 财务会计科目维护独立权限点：科目增改与凭证制单解耦，便于按岗位最小授权。
INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'fin:account:write'),
 ('TENANT_ADMIN', 'fin:account:write'),
 ('FINANCE_ACCOUNTANT', 'fin:account:write'),
 ('FINANCE_MANAGER', 'fin:account:write');

-- 工作台入口权限：财务与 HR 岗位此前只授予业务权限点，缺少 workbench:read 会在
-- 应用中心返回 403（无权限访问该资源：workbench:read），导致无法从工作台启动微应用。
INSERT INTO role_permission (role, permission) VALUES
 ('FINANCE_ACCOUNTANT', 'workbench:read'),
 ('FINANCE_ACCOUNTANT', 'workbench:message:write'),
 ('FINANCE_ACCOUNTANT', 'workbench:app:subscribe'),
 ('FINANCE_MANAGER', 'workbench:read'),
 ('FINANCE_MANAGER', 'workbench:message:write'),
 ('FINANCE_MANAGER', 'workbench:app:subscribe'),
 ('HR_ADMIN', 'workbench:read'),
 ('HR_ADMIN', 'workbench:message:write'),
 ('HR_ADMIN', 'workbench:app:subscribe'),
 ('HR_MANAGER', 'workbench:read'),
 ('HR_MANAGER', 'workbench:message:write'),
 ('HR_MANAGER', 'workbench:app:subscribe');
