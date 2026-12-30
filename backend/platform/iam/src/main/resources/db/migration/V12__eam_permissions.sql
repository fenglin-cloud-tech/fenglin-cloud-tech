-- 固定资产（FL-EAM-01）权限点：查询、资产维护、处置、折旧计提、盘点维护五级授权。
-- 与 backend/domains/eam 的 @RequirePermission 一一对应，缺权限时域内二次校验返回 403。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'eam:read'),
 ('PLATFORM_ADMIN', 'eam:asset:write'),
 ('PLATFORM_ADMIN', 'eam:asset:dispose'),
 ('PLATFORM_ADMIN', 'eam:depreciation:run'),
 ('PLATFORM_ADMIN', 'eam:inventory:write'),
 ('TENANT_ADMIN', 'eam:read'),
 ('TENANT_ADMIN', 'eam:asset:write'),
 ('TENANT_ADMIN', 'eam:asset:dispose'),
 ('TENANT_ADMIN', 'eam:depreciation:run'),
 ('TENANT_ADMIN', 'eam:inventory:write'),
 ('FINANCE_MANAGER', 'eam:read'),
 ('FINANCE_MANAGER', 'eam:asset:write'),
 ('FINANCE_MANAGER', 'eam:asset:dispose'),
 ('FINANCE_MANAGER', 'eam:depreciation:run'),
 ('FINANCE_MANAGER', 'eam:inventory:write'),
 ('FINANCE_ACCOUNTANT', 'eam:read'),
 ('FINANCE_ACCOUNTANT', 'eam:depreciation:run'),
 ('FINANCE_ACCOUNTANT', 'eam:inventory:write'),
 ('HR_ADMIN', 'eam:read');
