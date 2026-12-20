-- 计费 / 套件 / 租户管理权限点（设计文档 04 §2.1、02 §6）。
-- 只增不改：新增权限点追加到既有角色。
INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'admin.billing.read'),
 ('PLATFORM_ADMIN', 'admin.billing.write'),
 ('PLATFORM_ADMIN', 'admin.billing.price'),
 ('PLATFORM_ADMIN', 'admin.billing.invoice'),
 ('PLATFORM_ADMIN', 'admin.suite.read'),
 ('PLATFORM_ADMIN', 'admin.suite.install'),
 ('PLATFORM_ADMIN', 'admin.suite.uninstall'),
 ('PLATFORM_ADMIN', 'admin.tenant.write'),
 ('PLATFORM_ADMIN', 'billing:read'),
 ('TENANT_ADMIN', 'billing:read'),
 ('TENANT_ADMIN', 'billing:invoice:apply');
