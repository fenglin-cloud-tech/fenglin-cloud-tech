INSERT INTO app_user (id, username, password_hash, display_name, status) VALUES
 ('u_platform', 'platformadmin', '$2b$10$UTx32vMVagsHKTL2iyN8du9MrnJN8i3H3vlRTVLKS.pQ68CH0gv5S', '平台管理员', 'ACTIVE'),
 ('u_tadmin',   'tenantadmin',   '$2b$10$jjbzU/7YjvsYt78WeoqoseAj/5507fW7hewbQcK2MBXAyh38Gy0aG', '租户管理员', 'ACTIVE'),
 ('u_zhangsan', 'zhangsan',      '$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '张三', 'ACTIVE'),
 ('u_lisi',     'lisi',          '$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '李四', 'ACTIVE');

INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles) VALUES
 ('u_platform', 'tnt_platform', '丰麟云枢平台', 'PLATFORM_ADMIN'),
 ('u_platform', 'tnt_demo',     '丰麟云创示范集团', 'PLATFORM_ADMIN'),
 ('u_tadmin',   'tnt_demo',     '丰麟云创示范集团', 'TENANT_ADMIN'),
 ('u_zhangsan', 'tnt_demo',     '丰麟云创示范集团', 'EMPLOYEE'),
 ('u_lisi',     'tnt_second',   '丰麟云创制造示范', 'EMPLOYEE');

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'workbench.access'),
 ('PLATFORM_ADMIN', 'admin.tenant.read'),
 ('PLATFORM_ADMIN', 'admin.audit.read'),
 ('PLATFORM_ADMIN', 'audit.read'),
 ('PLATFORM_ADMIN', 'expense.report.read'),
 ('PLATFORM_ADMIN', 'expense.report.submit'),
 ('TENANT_ADMIN', 'workbench.access'),
 ('TENANT_ADMIN', 'tenant.user.read'),
 ('TENANT_ADMIN', 'audit.read'),
 ('TENANT_ADMIN', 'expense.report.read'),
 ('TENANT_ADMIN', 'expense.report.submit'),
 ('EMPLOYEE', 'workbench.access'),
 ('EMPLOYEE', 'expense.report.read'),
 ('EMPLOYEE', 'expense.report.submit');
