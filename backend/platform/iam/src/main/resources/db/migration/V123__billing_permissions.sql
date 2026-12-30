-- 计费权限点（设计 04 §2.1、02 §6，backend/platform/iam V123）。
-- 去重：admin.tenant.write / admin.suite.read / admin.suite.install / admin.suite.uninstall
-- 已在 V122__suite_permissions.sql 授予，本迁移只保留计费增量，避免 role_permission 主键冲突。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'admin.billing.read'),
 ('PLATFORM_ADMIN', 'admin.billing.write'),
 ('PLATFORM_ADMIN', 'admin.billing.price'),
 ('PLATFORM_ADMIN', 'admin.billing.invoice'),
 ('PLATFORM_ADMIN', 'billing:read'),
 ('TENANT_ADMIN', 'billing:read'),
 ('TENANT_ADMIN', 'billing:invoice:apply');
