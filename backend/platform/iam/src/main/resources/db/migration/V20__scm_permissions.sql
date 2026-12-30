-- 供应链（FL-SCM-01）权限点：供应商管理、采购管理、库存与仓储。
-- 与 backend/domains/scm 中 ScmController 的 @RequirePermission 一一对应。
-- 采购经理负责供应商准入与采购审批；仓管员负责库存作业与盘点差异调整。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'scm:supplier:read'),
 ('PLATFORM_ADMIN', 'scm:supplier:write'),
 ('PLATFORM_ADMIN', 'scm:supplier:approve'),
 ('PLATFORM_ADMIN', 'scm:purchase:read'),
 ('PLATFORM_ADMIN', 'scm:purchase:write'),
 ('PLATFORM_ADMIN', 'scm:purchase:approve'),
 ('PLATFORM_ADMIN', 'scm:inventory:read'),
 ('PLATFORM_ADMIN', 'scm:inventory:write'),
 ('PLATFORM_ADMIN', 'scm:inventory:adjust'),
 ('TENANT_ADMIN', 'scm:supplier:read'),
 ('TENANT_ADMIN', 'scm:supplier:write'),
 ('TENANT_ADMIN', 'scm:supplier:approve'),
 ('TENANT_ADMIN', 'scm:purchase:read'),
 ('TENANT_ADMIN', 'scm:purchase:write'),
 ('TENANT_ADMIN', 'scm:purchase:approve'),
 ('TENANT_ADMIN', 'scm:inventory:read'),
 ('TENANT_ADMIN', 'scm:inventory:write'),
 ('TENANT_ADMIN', 'scm:inventory:adjust'),
 ('PROCUREMENT_MANAGER', 'scm:supplier:read'),
 ('PROCUREMENT_MANAGER', 'scm:supplier:write'),
 ('PROCUREMENT_MANAGER', 'scm:supplier:approve'),
 ('PROCUREMENT_MANAGER', 'scm:purchase:read'),
 ('PROCUREMENT_MANAGER', 'scm:purchase:write'),
 ('PROCUREMENT_MANAGER', 'scm:purchase:approve'),
 ('PROCUREMENT_MANAGER', 'scm:inventory:read'),
 ('WAREHOUSE_KEEPER', 'scm:inventory:read'),
 ('WAREHOUSE_KEEPER', 'scm:inventory:write'),
 ('WAREHOUSE_KEEPER', 'scm:inventory:adjust'),
 ('WAREHOUSE_KEEPER', 'scm:purchase:read');
