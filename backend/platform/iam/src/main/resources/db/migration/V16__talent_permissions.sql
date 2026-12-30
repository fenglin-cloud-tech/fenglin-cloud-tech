-- 招聘与人才（FL-HCM-03）、绩效与目标（FL-HCM-04）权限点：
-- 招聘查询/维护/Offer 审批，绩效查询/维护/周期关闭。
-- 与 backend/domains/hcm 的 @RequirePermission 一一对应，缺权限时网关与域内二次校验均返回 403。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'hcm:recruit:read'),
 ('PLATFORM_ADMIN', 'hcm:recruit:write'),
 ('PLATFORM_ADMIN', 'hcm:recruit:approve'),
 ('PLATFORM_ADMIN', 'hcm:perf:read'),
 ('PLATFORM_ADMIN', 'hcm:perf:write'),
 ('PLATFORM_ADMIN', 'hcm:perf:close'),
 ('TENANT_ADMIN', 'hcm:recruit:read'),
 ('TENANT_ADMIN', 'hcm:recruit:write'),
 ('TENANT_ADMIN', 'hcm:recruit:approve'),
 ('TENANT_ADMIN', 'hcm:perf:read'),
 ('TENANT_ADMIN', 'hcm:perf:write'),
 ('TENANT_ADMIN', 'hcm:perf:close'),
 ('HR_ADMIN', 'hcm:recruit:read'),
 ('HR_ADMIN', 'hcm:recruit:write'),
 ('HR_ADMIN', 'hcm:recruit:approve'),
 ('HR_ADMIN', 'hcm:perf:read'),
 ('HR_ADMIN', 'hcm:perf:write'),
 ('HR_ADMIN', 'hcm:perf:close'),
 ('HR_MANAGER', 'hcm:recruit:read'),
 ('HR_MANAGER', 'hcm:recruit:write'),
 ('HR_MANAGER', 'hcm:perf:read'),
 ('HR_MANAGER', 'hcm:perf:write'),
 ('EMPLOYEE', 'hcm:perf:read'),
 ('EMPLOYEE', 'hcm:perf:write');
