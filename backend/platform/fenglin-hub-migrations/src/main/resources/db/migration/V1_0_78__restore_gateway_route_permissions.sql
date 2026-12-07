-- B1：确保网关路由管理的权限点本身处于启用状态。
-- 历史库存在 hub_permission 8109/8110 被软删的漂移，导致即使角色已授权，
-- auth 权限解析因 JOIN hub_permission p ON ... AND p.deleted = 0 而丢弃该权限。
SET search_path TO fenglin_hub, public;

INSERT INTO hub_permission (id, code, name, type, domain, sort, deleted)
VALUES (8109, 'hub:gw:route:write', '网关路由管理', 'API', 'gateway', 9, 0),
       (8110, 'hub:gw:route:read', '网关路由查看', 'API', 'gateway', 10, 0)
ON CONFLICT (code) DO UPDATE
   SET deleted = 0,
       updated_at = now();
