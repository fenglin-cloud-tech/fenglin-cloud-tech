-- 制造（FL-MOM）权限点：工艺与 BOM（主数据、BOM、工艺路线、设计变更）与生产计划（MPS/MRP/产能/APS/工单）。
-- 与 backend/domains/mom 中 MomController 的 @RequirePermission 一一对应。
-- 生产计划员负责 BOM 发布、计划运行与工单下达；采购经理可只读 BOM，仓管员可只读计划。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'mom:bom:read'),
 ('PLATFORM_ADMIN', 'mom:bom:write'),
 ('PLATFORM_ADMIN', 'mom:bom:release'),
 ('PLATFORM_ADMIN', 'mom:plan:read'),
 ('PLATFORM_ADMIN', 'mom:plan:write'),
 ('PLATFORM_ADMIN', 'mom:plan:run'),
 ('TENANT_ADMIN', 'mom:bom:read'),
 ('TENANT_ADMIN', 'mom:bom:write'),
 ('TENANT_ADMIN', 'mom:bom:release'),
 ('TENANT_ADMIN', 'mom:plan:read'),
 ('TENANT_ADMIN', 'mom:plan:write'),
 ('TENANT_ADMIN', 'mom:plan:run'),
 ('PRODUCTION_PLANNER', 'mom:bom:read'),
 ('PRODUCTION_PLANNER', 'mom:bom:write'),
 ('PRODUCTION_PLANNER', 'mom:bom:release'),
 ('PRODUCTION_PLANNER', 'mom:plan:read'),
 ('PRODUCTION_PLANNER', 'mom:plan:write'),
 ('PRODUCTION_PLANNER', 'mom:plan:run'),
 ('PROCUREMENT_MANAGER', 'mom:bom:read'),
 ('PROCUREMENT_MANAGER', 'mom:plan:read'),
 ('WAREHOUSE_KEEPER', 'mom:plan:read');
