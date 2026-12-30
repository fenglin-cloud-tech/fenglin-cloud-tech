-- 客户（FL-CRM-01）P2 批次二扩展权限点：售后服务与工单、渠道与经销。
-- 与 backend/domains/crm 中 CrmServiceController / CrmChannelController 的 @RequirePermission 一一对应。
-- 服务派单与 SLA 升级使用独立 crm:service:dispatch；返利结算使用独立 crm:channel:settle。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'crm:service:read'),
 ('PLATFORM_ADMIN', 'crm:service:write'),
 ('PLATFORM_ADMIN', 'crm:service:dispatch'),
 ('PLATFORM_ADMIN', 'crm:channel:read'),
 ('PLATFORM_ADMIN', 'crm:channel:write'),
 ('PLATFORM_ADMIN', 'crm:channel:settle'),
 ('TENANT_ADMIN', 'crm:service:read'),
 ('TENANT_ADMIN', 'crm:service:write'),
 ('TENANT_ADMIN', 'crm:service:dispatch'),
 ('TENANT_ADMIN', 'crm:channel:read'),
 ('TENANT_ADMIN', 'crm:channel:write'),
 ('TENANT_ADMIN', 'crm:channel:settle'),
 ('SALES_MANAGER', 'crm:service:read'),
 ('SALES_MANAGER', 'crm:service:write'),
 ('SALES_MANAGER', 'crm:service:dispatch'),
 ('SALES_MANAGER', 'crm:channel:read'),
 ('SALES_MANAGER', 'crm:channel:write'),
 ('SALES_MANAGER', 'crm:channel:settle'),
 ('SALES_REP', 'crm:service:read'),
 ('SALES_REP', 'crm:service:write'),
 ('SALES_REP', 'crm:channel:read'),
 ('FINANCE_VIEWER', 'crm:channel:read');
