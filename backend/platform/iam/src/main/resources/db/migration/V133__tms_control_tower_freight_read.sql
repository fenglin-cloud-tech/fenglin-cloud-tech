-- 运输控制塔 KPI 前置读权限（P3 回归：调度员进入 TMS 首页时
-- GET /api/scm/freight/calcs 与 /api/scm/freight/reconciliations 返回 403）。
-- 背景：控制塔顶部展示「待确认运费/待对账」计数，需要运费计算单与对账单的只读权限；
-- V125 仅给 PLATFORM_ADMIN 授予了细粒度读权限，租户运输角色缺失。
-- 仅补两个只读权限点，不授予任何运费写/确认/发布权限。
INSERT INTO role_permission (role, permission) VALUES
 ('TMS_DISPATCHER', 'scm:freight:calc:read'),
 ('TMS_DISPATCHER', 'scm:freight:recon:read'),
 ('FLEET_MANAGER', 'scm:freight:calc:read'),
 ('FLEET_MANAGER', 'scm:freight:recon:read');
