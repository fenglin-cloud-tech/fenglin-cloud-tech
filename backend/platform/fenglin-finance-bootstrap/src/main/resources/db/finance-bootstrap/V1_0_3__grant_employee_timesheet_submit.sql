-- 云财员工工时：授予 EMPLOYEE 工时自助权限（可重复执行）
-- biz:finance:timesheet:submit 是 FinanceProjectController 中 /timesheets/my、
-- /projects/{id}/timesheets 等自助接口实际校验的权限码，门户「我的工时」依赖该码；
-- 此前仅 TENANT_ADMIN 持有，导致普通员工进入「我的工时」时被前端守卫与后端同时拒绝。
SET search_path TO fenglin_hub, public;

INSERT INTO hub_role_permission (id, tenant_id, role_id, permission_code, created_at, deleted, version)
SELECT (extract(epoch FROM clock_timestamp()) * 1000)::bigint * 1000 + row_number() OVER (),
       r.tenant_id,
       r.id,
       'biz:finance:timesheet:submit',
       now(),
       0,
       0
FROM hub_role r
JOIN hub_permission p ON p.code = 'biz:finance:timesheet:submit' AND p.deleted = 0
WHERE r.code = 'EMPLOYEE' AND r.deleted = 0
ON CONFLICT (tenant_id, role_id, permission_code) DO NOTHING;
