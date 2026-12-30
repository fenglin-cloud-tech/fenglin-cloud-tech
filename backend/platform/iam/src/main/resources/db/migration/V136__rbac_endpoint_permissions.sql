-- RBAC 收口（第 3 章 R14）：补齐「代码中已声明、权限种子从未授予」的权限点。
--
-- 背景：V130 之后权限点按域下发，但下列 8 个权限点只出现在 @RequirePermission 中，
-- 任何角色（PLATFORM_ADMIN 除外）都拿不到，导致对应端点对租户侧一律 403：
--   admin.connector.*   连接器目录/实例/死信管理（平台运维视角）
--   cln:registration:self 门诊登记员查询本人登记记录
--   edu.academic.read / edu.admission.write / edu.student.read / edu.tuition.read
--                       教育开放 API（/open/v1/edu/**）自助查询用的点号风格权限
--   search:index:admin  统一搜索索引任务管理
--
-- 本迁移只做「授予」，不新增权限点定义、不改表结构，保持现有演示角色（TENANT_ADMIN 与
-- 各域业务角色）可用；版本号 V136 顺延，避让现存 V102–V135 号段。
INSERT INTO role_permission (role, permission) VALUES
 ('TENANT_ADMIN', 'admin.connector.read'),
 ('TENANT_ADMIN', 'admin.connector.write'),
 ('SYSTEM_ADMIN', 'admin.connector.read'),
 ('SYSTEM_ADMIN', 'admin.connector.write'),
 ('CLN_REGISTRATION_CLERK', 'cln:registration:self'),
 ('CLN_CASHIER', 'cln:registration:self'),
 ('CLN_NURSE', 'cln:registration:self'),
 ('TENANT_ADMIN', 'cln:registration:self'),
 ('EDU_ADMISSION_OFFICER', 'edu.academic.read'),
 ('EDU_ADMISSION_OFFICER', 'edu.admission.write'),
 ('EDU_ADMISSION_OFFICER', 'edu.student.read'),
 ('EDU_ADMISSION_OFFICER', 'edu.tuition.read'),
 ('EDU_REGISTRAR', 'edu.academic.read'),
 ('EDU_REGISTRAR', 'edu.student.read'),
 ('EDU_REGISTRAR', 'edu.tuition.read'),
 ('EDU_TEACHER', 'edu.academic.read'),
 ('TENANT_ADMIN', 'edu.academic.read'),
 ('TENANT_ADMIN', 'edu.admission.write'),
 ('TENANT_ADMIN', 'edu.student.read'),
 ('TENANT_ADMIN', 'edu.tuition.read'),
 ('TENANT_ADMIN', 'search:index:admin'),
 ('SYSTEM_ADMIN', 'search:index:admin');
