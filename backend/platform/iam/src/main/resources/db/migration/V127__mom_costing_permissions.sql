-- 制造（FL-MOM）制造成本核算（MOM-V01）权限点：成本查询 mom:cost:read、成本运行/结算 mom:cost:run。
-- 与 backend/domains/mom 中 MomController 成本端点（/api/mom/cost/**）的 @RequirePermission 一一对应，
-- 补齐 V26/V27 未覆盖的 MOM-V01 成本权限，避免生产 IAM 下无角色可查/可运行成本核算。
-- 只读与运行分离：财务与生产管理角色可查询成本，仅财务岗位与平台/租户管理员可发起成本卷积与结算。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'mom:cost:read'),
 ('PLATFORM_ADMIN', 'mom:cost:run'),

 ('TENANT_ADMIN', 'mom:cost:read'),
 ('TENANT_ADMIN', 'mom:cost:run'),

 ('FINANCE_MANAGER', 'mom:cost:read'),
 ('FINANCE_MANAGER', 'mom:cost:run'),
 ('FINANCE_ACCOUNTANT', 'mom:cost:read'),
 ('FINANCE_ACCOUNTANT', 'mom:cost:run'),

 ('FINANCE_AUDITOR', 'mom:cost:read'),
 ('FINANCE_VIEWER', 'mom:cost:read'),
 ('PRODUCTION_PLANNER', 'mom:cost:read'),
 ('WORKSHOP_SUPERVISOR', 'mom:cost:read');
