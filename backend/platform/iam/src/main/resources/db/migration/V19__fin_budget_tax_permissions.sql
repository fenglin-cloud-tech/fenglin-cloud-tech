-- 全面预算（FL-FIN-04）与税务与发票（FL-FIN-05）权限点。
-- 与 backend/domains/fin 中 FinBudgetController / FinTaxController 的 @RequirePermission 一一对应：
-- 预算查询/维护/审批，税务查询/维护/申报（发票查验、纳税申报与缴款确认）。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'fin:budget:read'),
 ('PLATFORM_ADMIN', 'fin:budget:write'),
 ('PLATFORM_ADMIN', 'fin:budget:approve'),
 ('PLATFORM_ADMIN', 'fin:tax:read'),
 ('PLATFORM_ADMIN', 'fin:tax:write'),
 ('PLATFORM_ADMIN', 'fin:tax:file'),
 ('TENANT_ADMIN', 'fin:budget:read'),
 ('TENANT_ADMIN', 'fin:budget:write'),
 ('TENANT_ADMIN', 'fin:budget:approve'),
 ('TENANT_ADMIN', 'fin:tax:read'),
 ('TENANT_ADMIN', 'fin:tax:write'),
 ('TENANT_ADMIN', 'fin:tax:file'),
 ('FINANCE_ACCOUNTANT', 'fin:budget:read'),
 ('FINANCE_ACCOUNTANT', 'fin:budget:write'),
 ('FINANCE_ACCOUNTANT', 'fin:tax:read'),
 ('FINANCE_ACCOUNTANT', 'fin:tax:write'),
 ('FINANCE_ACCOUNTANT', 'fin:tax:file'),
 ('FINANCE_MANAGER', 'fin:budget:read'),
 ('FINANCE_MANAGER', 'fin:budget:approve'),
 ('FINANCE_MANAGER', 'fin:tax:read'),
 ('FINANCE_MANAGER', 'fin:tax:file');
