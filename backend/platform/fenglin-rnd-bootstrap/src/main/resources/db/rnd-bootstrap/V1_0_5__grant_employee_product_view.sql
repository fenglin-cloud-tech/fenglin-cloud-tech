-- 云研门户「我的贡献」自定义区间产品选择补权（纯数据迁移，无 DDL）
-- 页面加载产品下拉需要 GET /products 的 biz:devops:product:view；
-- EMPLOYEE 仅有贡献自助查看权限时下拉为空，无法按产品查询区间。补授各租户 EMPLOYEE。
SET search_path TO fenglin_hub, public;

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
WHERE r.code = 'EMPLOYEE' AND r.deleted = 0
  AND p.code = 'biz:devops:product:view'
ON CONFLICT (tenant_id, role_id, permission_code) DO NOTHING;
