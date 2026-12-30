-- 培训与学习（FL-HCM-06）权限点：课程、讲师、计划预算、班次排课、报名、签到、
-- 考试与题库、证书与档案的查询/维护/发布审批。
-- 与 backend/domains/hcm 的 TrainingController @RequirePermission 一一对应：
-- 员工自助具备 read/write 以完成报名与签到，管理类写操作由域内数据范围二次校验。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'hcm:training:read'),
 ('PLATFORM_ADMIN', 'hcm:training:write'),
 ('PLATFORM_ADMIN', 'hcm:training:publish'),
 ('TENANT_ADMIN', 'hcm:training:read'),
 ('TENANT_ADMIN', 'hcm:training:write'),
 ('TENANT_ADMIN', 'hcm:training:publish'),
 ('HR_ADMIN', 'hcm:training:read'),
 ('HR_ADMIN', 'hcm:training:write'),
 ('HR_ADMIN', 'hcm:training:publish'),
 ('HR_MANAGER', 'hcm:training:read'),
 ('HR_MANAGER', 'hcm:training:write'),
 ('EMPLOYEE', 'hcm:training:read'),
 ('EMPLOYEE', 'hcm:training:write');
