-- 商旅与差旅（FL-FIN-02）、资金与银企（FL-FIN-06）、集团合并（FL-FIN-09）权限点。
-- 与 backend/domains/fin 中 FinTravelController / FinTreasuryController /
-- FinConsolidationController 的 @RequirePermission 一一对应：
-- 商旅查询/维护/审批，资金查询/维护/执行，合并查询/维护/运行。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'fin:travel:read'),
 ('PLATFORM_ADMIN', 'fin:travel:write'),
 ('PLATFORM_ADMIN', 'fin:travel:approve'),
 ('PLATFORM_ADMIN', 'fin:treasury:read'),
 ('PLATFORM_ADMIN', 'fin:treasury:write'),
 ('PLATFORM_ADMIN', 'fin:treasury:execute'),
 ('PLATFORM_ADMIN', 'fin:consolidation:read'),
 ('PLATFORM_ADMIN', 'fin:consolidation:write'),
 ('PLATFORM_ADMIN', 'fin:consolidation:run'),
 ('TENANT_ADMIN', 'fin:travel:read'),
 ('TENANT_ADMIN', 'fin:travel:write'),
 ('TENANT_ADMIN', 'fin:travel:approve'),
 ('TENANT_ADMIN', 'fin:treasury:read'),
 ('TENANT_ADMIN', 'fin:treasury:write'),
 ('TENANT_ADMIN', 'fin:treasury:execute'),
 ('TENANT_ADMIN', 'fin:consolidation:read'),
 ('TENANT_ADMIN', 'fin:consolidation:write'),
 ('TENANT_ADMIN', 'fin:consolidation:run'),
 ('FINANCE_ACCOUNTANT', 'fin:travel:read'),
 ('FINANCE_ACCOUNTANT', 'fin:travel:write'),
 ('FINANCE_ACCOUNTANT', 'fin:treasury:read'),
 ('FINANCE_ACCOUNTANT', 'fin:treasury:write'),
 ('FINANCE_ACCOUNTANT', 'fin:consolidation:read'),
 ('FINANCE_ACCOUNTANT', 'fin:consolidation:write'),
 ('FINANCE_MANAGER', 'fin:travel:read'),
 ('FINANCE_MANAGER', 'fin:travel:approve'),
 ('FINANCE_MANAGER', 'fin:treasury:read'),
 ('FINANCE_MANAGER', 'fin:treasury:execute'),
 ('FINANCE_MANAGER', 'fin:consolidation:read'),
 ('FINANCE_MANAGER', 'fin:consolidation:run');
