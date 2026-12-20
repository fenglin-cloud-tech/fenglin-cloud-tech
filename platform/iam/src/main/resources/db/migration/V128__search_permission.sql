-- 统一搜索权限点：SearchController 以 @RequirePermission({"search:read"}) 保护 /api/search/**，
-- 但历史权限种子（V5 工作台权限、各域权限）从未授予该权限点，导致任何账号访问全局搜索均为 403。
-- 本迁移补齐用户端角色：平台管理员、租户管理员与员工均可在已订阅单元范围内检索。
INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'search:read'),
 ('TENANT_ADMIN', 'search:read'),
 ('EMPLOYEE', 'search:read');
