-- 调度员班次写权限补齐（复测 DEF-08）：
-- TMS_DISPATCHER 承担车辆/司机排班，V131 只补了 scm:tms:shift:read，
-- 页面「新建司机班次」调用 POST /api/scm/tms/driver-shifts 返回
-- 403 FL100403 scm:tms:shift:write，导致派车前置的班次无法由调度员自助建立。
-- 本迁移仅补授予班次写权限（调度职责范围内），不涉及订单/派车以外的域。

INSERT INTO role_permission (role, permission)
SELECT 'TMS_DISPATCHER', 'scm:tms:shift:write'
 WHERE NOT EXISTS (
        SELECT 1 FROM role_permission rp
         WHERE rp.role = 'TMS_DISPATCHER' AND rp.permission = 'scm:tms:shift:write');
