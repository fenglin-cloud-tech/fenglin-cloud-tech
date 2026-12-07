-- 云研员工自助权限补充（可重复执行）
--   biz:devops:requirement:self:view   GET /requirements/my  按 assignee_id = 当前用户
-- 授予各租户 TENANT_ADMIN、EMPLOYEE 与 PLATFORM_ADMIN 角色。
SET search_path TO fenglin_hub, public;

INSERT INTO hub_permission (id, code, name, type, domain, sort, deleted)
VALUES (10649, 'biz:devops:requirement:self:view', '我的需求查看', 'API', 'devops', 81, 0)
ON CONFLICT (code) DO NOTHING;

INSERT INTO hub_role_permission (id, tenant_id, role_id, permission_code, created_at, deleted, version)
SELECT (extract(epoch FROM clock_timestamp()) * 1000)::bigint * 1000 + row_number() OVER (),
       r.tenant_id,
       r.id,
       p.code,
       now(),
       0,
       0
FROM hub_role r
JOIN hub_permission p ON p.domain = 'devops' AND p.deleted = 0
WHERE r.code IN ('TENANT_ADMIN', 'EMPLOYEE', 'PLATFORM_ADMIN') AND r.deleted = 0
  AND p.code = 'biz:devops:requirement:self:view'
ON CONFLICT (tenant_id, role_id, permission_code) DO NOTHING;
