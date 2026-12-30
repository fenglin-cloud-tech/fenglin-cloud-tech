-- P5 演示补齐：第二租户增加租户管理员，作为无直属上级员工的回退审批人。
-- 口令与演示员工账号一致（V106 起统一置为不可用，只能由部署侧注入），仅用于本地联调。

INSERT INTO app_user (id, username, password_hash, display_name, status) VALUES
 ('u_tadmin2', 'tenantadmin2', '$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '制造租户管理员', 'ACTIVE');

INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles) VALUES
 ('u_tadmin2', 'tnt_second', '丰麟云创制造示范', 'TENANT_ADMIN');
