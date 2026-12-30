-- 套件与租户管理权限点（设计 04 §2.4，backend/platform/iam V122）。
-- admin.* 只授予平台角色；租户角色禁止持有（安装时校验）。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'admin.tenant.write'),
 ('PLATFORM_ADMIN', 'admin.suite.read'),
 ('PLATFORM_ADMIN', 'admin.suite.write'),
 ('PLATFORM_ADMIN', 'admin.suite.publish'),
 ('PLATFORM_ADMIN', 'admin.suite.install'),
 ('PLATFORM_ADMIN', 'admin.suite.uninstall'),
 ('OPERATOR', 'admin.suite.read'),
 ('OPERATOR', 'admin.suite.install');
