-- 物流运输角色读权限补齐（P3 回归：TMS_DISPATCHER 访问订单/派车列表 403）。
-- 背景：TMS 前端建单派车的必需前置是「能读订单池、能读派车单、能读车辆与班次」，
-- V125 只授予了 scm:tms:order:write / dispatch:write，读权限点缺失导致
-- GET /api/scm/tms/orders、/tms/dispatches、/tms/vehicles、/tms/driver-shifts 均 403，
-- 页面无法进入建单派车闭环。本迁移按职责补齐读权限，不授予任何跨域写权限。
INSERT INTO role_permission (role, permission) VALUES
 ('TMS_DISPATCHER', 'scm:tms:order:read'),
 ('TMS_DISPATCHER', 'scm:tms:dispatch:read'),
 ('TMS_DISPATCHER', 'scm:tms:vehicle:read'),
 ('TMS_DISPATCHER', 'scm:tms:shift:read'),
 ('TMS_DISPATCHER', 'scm:tms:alert:read'),
 ('TMS_DISPATCHER', 'scm:tms:geofence:read'),
 ('FLEET_MANAGER', 'scm:tms:order:read'),
 ('FLEET_MANAGER', 'scm:tms:dispatch:read'),
 ('FLEET_MANAGER', 'scm:tms:vehicle:read'),
 ('FLEET_MANAGER', 'scm:tms:shift:read'),
 ('FLEET_MANAGER', 'scm:tms:alert:read'),
 ('DRIVER', 'scm:tms:order:read'),
 ('DRIVER', 'scm:tms:dispatch:read');
