-- 套件工厂权限点（设计 any-01 §6.2、§7.1，backend/platform/iam V124）。
-- admin.suite.read/write/publish 已在 V122 授予；本迁移补齐评审与租户自定义权限。
-- admin.* 原则只授予平台角色；admin.suite.customization.* 例外授予 TENANT_ADMIN
-- （租户控制台的自定义入口，作用域被 tenant_id 隔离，不含跨租户能力）。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'admin.suite.review'),
 ('PLATFORM_ADMIN', 'admin.suite.customization.read'),
 ('PLATFORM_ADMIN', 'admin.suite.customization.write'),
 ('SYSTEM_ADMIN', 'admin.suite.read'),
 ('SYSTEM_ADMIN', 'admin.suite.write'),
 ('SYSTEM_ADMIN', 'admin.suite.customization.read'),
 ('SYSTEM_ADMIN', 'admin.suite.customization.write'),
 ('TENANT_ADMIN', 'admin.suite.customization.read'),
 ('TENANT_ADMIN', 'admin.suite.customization.write');
