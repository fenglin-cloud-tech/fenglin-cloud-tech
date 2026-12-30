-- 供应链 SCM-04 物流与运输、SCM-05 需求计划与补货权限点。
-- 与 backend/domains/scm 中 ScmLogisticsController / ScmReplenishmentController 的
-- @RequirePermission 一一对应。
-- 物流与运输：read 查询、write 承运商/计划/运单/轨迹/异常、settle 运费结算与赔付核定。
-- 需求计划与补货：read 查询、write 策略与建议处置、run 预测与补货/齐套计算。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'scm:logistics:read'),
 ('PLATFORM_ADMIN', 'scm:logistics:write'),
 ('PLATFORM_ADMIN', 'scm:logistics:settle'),
 ('PLATFORM_ADMIN', 'scm:replenish:read'),
 ('PLATFORM_ADMIN', 'scm:replenish:write'),
 ('PLATFORM_ADMIN', 'scm:replenish:run'),
 ('TENANT_ADMIN', 'scm:logistics:read'),
 ('TENANT_ADMIN', 'scm:logistics:write'),
 ('TENANT_ADMIN', 'scm:logistics:settle'),
 ('TENANT_ADMIN', 'scm:replenish:read'),
 ('TENANT_ADMIN', 'scm:replenish:write'),
 ('TENANT_ADMIN', 'scm:replenish:run'),
 ('PROCUREMENT_MANAGER', 'scm:logistics:read'),
 ('PROCUREMENT_MANAGER', 'scm:logistics:write'),
 ('PROCUREMENT_MANAGER', 'scm:logistics:settle'),
 ('PROCUREMENT_MANAGER', 'scm:replenish:read'),
 ('PROCUREMENT_MANAGER', 'scm:replenish:write'),
 ('PROCUREMENT_MANAGER', 'scm:replenish:run'),
 ('WAREHOUSE_KEEPER', 'scm:logistics:read'),
 ('WAREHOUSE_KEEPER', 'scm:logistics:write'),
 ('WAREHOUSE_KEEPER', 'scm:replenish:read');
