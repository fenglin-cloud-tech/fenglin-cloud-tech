-- 设施与空间（EAM-02）权限点：设施查询/维护/预约、访客查询/登记。
-- 与 backend/domains/eam 的 EamFacilityController @RequirePermission 一一对应，缺权限时域内二次校验返回 403。
-- 行政（OA_ADMIN）负责空间与门禁维护；普通员工可查看设施、预约会议室并登记访客；
-- 财务可查看设施与能耗数据，设备工程师可处理物业工单。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'eam:facility:read'),
 ('PLATFORM_ADMIN', 'eam:facility:write'),
 ('PLATFORM_ADMIN', 'eam:facility:book'),
 ('PLATFORM_ADMIN', 'eam:visitor:read'),
 ('PLATFORM_ADMIN', 'eam:visitor:write'),
 ('TENANT_ADMIN', 'eam:facility:read'),
 ('TENANT_ADMIN', 'eam:facility:write'),
 ('TENANT_ADMIN', 'eam:facility:book'),
 ('TENANT_ADMIN', 'eam:visitor:read'),
 ('TENANT_ADMIN', 'eam:visitor:write'),
 ('OA_ADMIN', 'eam:facility:read'),
 ('OA_ADMIN', 'eam:facility:write'),
 ('OA_ADMIN', 'eam:facility:book'),
 ('OA_ADMIN', 'eam:visitor:read'),
 ('OA_ADMIN', 'eam:visitor:write'),
 ('HR_ADMIN', 'eam:facility:read'),
 ('HR_ADMIN', 'eam:facility:book'),
 ('HR_ADMIN', 'eam:visitor:read'),
 ('HR_ADMIN', 'eam:visitor:write'),
 ('EMPLOYEE', 'eam:facility:read'),
 ('EMPLOYEE', 'eam:facility:book'),
 ('EMPLOYEE', 'eam:visitor:read'),
 ('EMPLOYEE', 'eam:visitor:write'),
 ('FINANCE_MANAGER', 'eam:facility:read'),
 ('MAINTENANCE_TECHNICIAN', 'eam:facility:read'),
 ('MAINTENANCE_TECHNICIAN', 'eam:facility:write'),
 ('EQUIPMENT_ENGINEER', 'eam:facility:read'),
 ('EQUIPMENT_ENGINEER', 'eam:facility:write'),
 ('AUDITOR', 'eam:facility:read'),
 ('AUDITOR', 'eam:visitor:read');
