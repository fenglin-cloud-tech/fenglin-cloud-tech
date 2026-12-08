-- 云才 TAL-11 候选人标签字典写权限（纯数据迁移，无 DDL）
-- 1) 10730 talent:recruit:tag:manage 候选人标签字典维护（POST/PUT/DELETE /recruit/tags）
-- 2) 读接口沿用 talent:admin:candidate:list，不新增只读权限点，避免存量角色缺码。
-- 3) 授予各租户 TENANT_ADMIN。
SET search_path TO fenglin_hub, public;

INSERT INTO hub_permission (id, code, name, type, domain, sort, deleted)
VALUES (10730, 'talent:recruit:tag:manage', '候选人标签字典维护', 'API', 'talent', 53, 0)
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
JOIN hub_permission p ON p.deleted = 0
WHERE r.code = 'TENANT_ADMIN' AND r.deleted = 0
  AND p.code = 'talent:recruit:tag:manage'
ON CONFLICT (tenant_id, role_id, permission_code) DO NOTHING;
