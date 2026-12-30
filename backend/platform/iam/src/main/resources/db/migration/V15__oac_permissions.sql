-- 协同办公（FL-OAC-01）权限点：查询、公告维护、文档维护、会议维护与任务维护。
-- 与 backend/domains/oac 的 @RequirePermission 一一对应，缺权限时域内二次校验返回 403。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'oac:read'),
 ('PLATFORM_ADMIN', 'oac:announcement:write'),
 ('PLATFORM_ADMIN', 'oac:document:write'),
 ('PLATFORM_ADMIN', 'oac:meeting:write'),
 ('PLATFORM_ADMIN', 'oac:task:write'),
 ('TENANT_ADMIN', 'oac:read'),
 ('TENANT_ADMIN', 'oac:announcement:write'),
 ('TENANT_ADMIN', 'oac:document:write'),
 ('TENANT_ADMIN', 'oac:meeting:write'),
 ('TENANT_ADMIN', 'oac:task:write'),
 ('OA_ADMIN', 'oac:read'),
 ('OA_ADMIN', 'oac:announcement:write'),
 ('OA_ADMIN', 'oac:document:write'),
 ('OA_ADMIN', 'oac:meeting:write'),
 ('OA_ADMIN', 'oac:task:write'),
 ('HR_ADMIN', 'oac:read'),
 ('HR_ADMIN', 'oac:announcement:write'),
 ('HR_ADMIN', 'oac:meeting:write'),
 ('HR_ADMIN', 'oac:task:write'),
 ('EMPLOYEE', 'oac:read');
