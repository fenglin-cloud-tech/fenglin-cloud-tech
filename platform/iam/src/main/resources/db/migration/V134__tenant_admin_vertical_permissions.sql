-- 租户管理员与财务经理的行业权限补齐（复测 P3）：
-- 1) TENANT_ADMIN 作为租户内最高管理角色，应持有全部医疗（cln:*）权限，
--    此前只有工作台与平台域权限，进入医疗应用即 403；
-- 2) FINANCE_MANAGER 负责教育收费出账与退费审批，需具备教育收费**只读**权限
--    （fin:education:read）；出账/开票/退款等写权限仍由 PLATFORM_ADMIN 或
--    教育财务岗单独授予，避免财务经理越权改价。
-- 仅按既有权限码授权，不新增权限点；PLATFORM_ADMIN 仍为全局兜底。

INSERT INTO role_permission (role, permission)
SELECT 'TENANT_ADMIN', permission
  FROM (SELECT DISTINCT permission FROM role_permission WHERE permission LIKE 'cln:%') AS cln_perms
 WHERE NOT EXISTS (
        SELECT 1 FROM role_permission rp
         WHERE rp.role = 'TENANT_ADMIN' AND rp.permission = cln_perms.permission);

INSERT INTO role_permission (role, permission)
SELECT 'FINANCE_MANAGER', 'fin:education:read'
 WHERE NOT EXISTS (
        SELECT 1 FROM role_permission rp
         WHERE rp.role = 'FINANCE_MANAGER' AND rp.permission = 'fin:education:read');
