-- 协同办公（FL-OAC-03）行政服务权限点：用车、访客门禁、用品领用、订餐餐补、
-- 宿舍分配、行政费用与报销归集、行政服务台。
-- 与 backend/domains/oac 中 OacAdminController 的 @RequirePermission 一一对应：
-- 查询 oac:admin:read、提交与办理 oac:admin:write、审批与出库 oac:admin:approve。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'oac:admin:read'),
 ('PLATFORM_ADMIN', 'oac:admin:write'),
 ('PLATFORM_ADMIN', 'oac:admin:approve'),
 ('TENANT_ADMIN', 'oac:admin:read'),
 ('TENANT_ADMIN', 'oac:admin:write'),
 ('TENANT_ADMIN', 'oac:admin:approve'),
 ('OA_ADMIN', 'oac:admin:read'),
 ('OA_ADMIN', 'oac:admin:write'),
 ('OA_ADMIN', 'oac:admin:approve'),
 ('HR_ADMIN', 'oac:admin:read'),
 ('HR_ADMIN', 'oac:admin:write'),
 ('EMPLOYEE', 'oac:admin:read');
