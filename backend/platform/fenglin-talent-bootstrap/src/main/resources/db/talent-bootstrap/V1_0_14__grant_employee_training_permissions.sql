-- 云才 TAL-10 员工培训自助补权（纯数据迁移，无 DDL）
-- 门户「我的培训」已提供“上报进度/考试提交”入口，但 EMPLOYEE 角色缺少对应自助权限，
-- 导致真实员工点击后 403。补授：
-- 1) 8643 biz:talent:learning:progress 学习进度上报
-- 2) 8644 biz:talent:exam:submit       考试提交
-- 仅授各租户 EMPLOYEE，不扩大管理员权限面。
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
  AND p.code IN ('biz:talent:learning:progress', 'biz:talent:exam:submit')
ON CONFLICT (tenant_id, role_id, permission_code) DO NOTHING;
