-- B1：补齐网关路由管理的写权限授权。
-- 背景：hub:gw:route:write(8109) 早已在 V1_0_30 建点，但存量 TENANT_ADMIN 仅有 read，
-- 导致管理端可以进入网关页却无法发布/回滚/编辑；新租户由 TenantService 自动授予全部非 platform:* 权限。
-- 本迁移只做存量租户的幂等补齐：先恢复被软删的授权，再为缺失的 TENANT_ADMIN 插入。
SET search_path TO fenglin_hub, public;

UPDATE hub_role_permission rp
   SET deleted = 0,
       updated_at = now()
 WHERE rp.deleted = 1
   AND rp.permission_code IN ('hub:gw:route:read', 'hub:gw:route:write')
   AND rp.role_id IN (
       SELECT r.id FROM hub_role r WHERE r.code = 'TENANT_ADMIN' AND r.deleted = 0
   );

INSERT INTO hub_role_permission (id, tenant_id, role_id, permission_code, created_at, updated_at, deleted)
SELECT base.max_id + ROW_NUMBER() OVER (ORDER BY r.tenant_id, r.id, p.code) AS id,
       r.tenant_id,
       r.id,
       p.code,
       now(),
       now(),
       0
FROM hub_role r
JOIN hub_permission p
  ON p.deleted = 0
 AND p.code IN ('hub:gw:route:read', 'hub:gw:route:write')
CROSS JOIN (SELECT COALESCE(max(id), 0) AS max_id FROM hub_role_permission) base
WHERE r.code = 'TENANT_ADMIN'
  AND r.deleted = 0
ON CONFLICT (tenant_id, role_id, permission_code) DO NOTHING;
