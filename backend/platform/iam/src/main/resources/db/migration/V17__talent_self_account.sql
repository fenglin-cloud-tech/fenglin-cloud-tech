-- 招聘转员工/绩效自评演示账号：郑爽（emp_demo_010，已在 HCM V9 绑定 IAM）。
-- 补齐 IAM 账号与租户成员关系，使员工自助可登录并提交本人自评（EMPLOYEE 已具备 hcm:perf:read/write）。

INSERT INTO app_user (id, username, password_hash, display_name, status) VALUES
 ('u_zhengshuang', 'zhengshuang', '$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '郑爽', 'ACTIVE');

INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles) VALUES
 ('u_zhengshuang', 'tnt_demo', '丰麟云创示范集团', 'EMPLOYEE');
