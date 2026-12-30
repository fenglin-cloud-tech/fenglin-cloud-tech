-- 合同全生命周期（FL-GRC-01）权限点：查询、合同维护、审批、签署、归档五级授权。
-- 与 backend/domains/grc 的 @RequirePermission 一一对应，缺权限时域内二次校验返回 403。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'grc:read'),
 ('PLATFORM_ADMIN', 'grc:contract:write'),
 ('PLATFORM_ADMIN', 'grc:contract:approve'),
 ('PLATFORM_ADMIN', 'grc:contract:sign'),
 ('PLATFORM_ADMIN', 'grc:contract:archive'),
 ('TENANT_ADMIN', 'grc:read'),
 ('TENANT_ADMIN', 'grc:contract:write'),
 ('TENANT_ADMIN', 'grc:contract:approve'),
 ('TENANT_ADMIN', 'grc:contract:sign'),
 ('TENANT_ADMIN', 'grc:contract:archive'),
 ('FINANCE_MANAGER', 'grc:read'),
 ('FINANCE_MANAGER', 'grc:contract:write'),
 ('FINANCE_ACCOUNTANT', 'grc:read'),
 ('HR_ADMIN', 'grc:read'),
 ('HR_MANAGER', 'grc:read');
