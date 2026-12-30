-- 考勤与排班（FL-HCM-02）权限点：员工自助打卡、经理审批、HR 排班与月结三级授权。
-- 与 backend/domains/hcm 的 @RequirePermission 一一对应，缺权限时网关与域内二次校验均返回 403。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'att:read'),
 ('PLATFORM_ADMIN', 'att:clock'),
 ('PLATFORM_ADMIN', 'att:schedule:write'),
 ('PLATFORM_ADMIN', 'att:leave:approve'),
 ('PLATFORM_ADMIN', 'att:summary:close'),
 ('TENANT_ADMIN', 'att:read'),
 ('TENANT_ADMIN', 'att:clock'),
 ('TENANT_ADMIN', 'att:schedule:write'),
 ('TENANT_ADMIN', 'att:leave:approve'),
 ('TENANT_ADMIN', 'att:summary:close'),
 ('HR_ADMIN', 'att:read'),
 ('HR_ADMIN', 'att:clock'),
 ('HR_ADMIN', 'att:schedule:write'),
 ('HR_ADMIN', 'att:leave:approve'),
 ('HR_ADMIN', 'att:summary:close'),
 ('HR_MANAGER', 'att:read'),
 ('HR_MANAGER', 'att:clock'),
 ('HR_MANAGER', 'att:leave:approve'),
 ('EMPLOYEE', 'att:read'),
 ('EMPLOYEE', 'att:clock');
