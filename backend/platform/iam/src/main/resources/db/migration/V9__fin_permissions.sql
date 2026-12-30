-- 财务会计权限点与演示角色：制单、审核、记账、期间关账四类职责分离。
-- 财务共享演示账号：caiwu（财务会计，制单）、caiwuzhuguan（财务主管，审核/记账/关账）。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'fin:read'),
 ('PLATFORM_ADMIN', 'fin:voucher:write'),
 ('PLATFORM_ADMIN', 'fin:voucher:review'),
 ('PLATFORM_ADMIN', 'fin:voucher:post'),
 ('PLATFORM_ADMIN', 'fin:period:close'),
 ('PLATFORM_ADMIN', 'fin:report:read'),
 ('TENANT_ADMIN', 'fin:read'),
 ('TENANT_ADMIN', 'fin:voucher:write'),
 ('TENANT_ADMIN', 'fin:voucher:review'),
 ('TENANT_ADMIN', 'fin:voucher:post'),
 ('TENANT_ADMIN', 'fin:period:close'),
 ('TENANT_ADMIN', 'fin:report:read'),
 ('FINANCE_ACCOUNTANT', 'fin:read'),
 ('FINANCE_ACCOUNTANT', 'fin:voucher:write'),
 ('FINANCE_ACCOUNTANT', 'fin:report:read'),
 ('FINANCE_MANAGER', 'fin:read'),
 ('FINANCE_MANAGER', 'fin:voucher:review'),
 ('FINANCE_MANAGER', 'fin:voucher:post'),
 ('FINANCE_MANAGER', 'fin:period:close'),
 ('FINANCE_MANAGER', 'fin:report:read');

INSERT INTO app_user (id, username, password_hash, display_name, status) VALUES
 ('u_caiwu',      'caiwu',      '$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '陈会计', 'ACTIVE'),
 ('u_caiwuzhuguan','caiwuzhuguan','$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '周主管', 'ACTIVE');

INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles) VALUES
 ('u_caiwu',       'tnt_demo', '丰麟云创示范集团', 'FINANCE_ACCOUNTANT'),
 ('u_caiwuzhuguan', 'tnt_demo', '丰麟云创示范集团', 'FINANCE_MANAGER');
