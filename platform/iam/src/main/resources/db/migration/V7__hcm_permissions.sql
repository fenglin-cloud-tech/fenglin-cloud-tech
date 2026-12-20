-- 组织人事权限点与演示角色：HR 管理员、HR 经理、员工自助三级数据范围由 HCM 服务按角色解析。
-- 账号开通/停用由 HCM 调用 IAM 内部接口完成，这里补充演示用 HR 账号（初始口令同员工演示账号）。

INSERT INTO role_permission (role, permission) VALUES
 ('PLATFORM_ADMIN', 'hcm:read'),
 ('PLATFORM_ADMIN', 'hcm:employee:write'),
 ('PLATFORM_ADMIN', 'hcm:org:write'),
 ('PLATFORM_ADMIN', 'hcm:employee:offboard'),
 ('TENANT_ADMIN', 'hcm:read'),
 ('TENANT_ADMIN', 'hcm:employee:write'),
 ('TENANT_ADMIN', 'hcm:org:write'),
 ('TENANT_ADMIN', 'hcm:employee:offboard'),
 ('HR_ADMIN', 'hcm:read'),
 ('HR_ADMIN', 'hcm:employee:write'),
 ('HR_ADMIN', 'hcm:org:write'),
 ('HR_ADMIN', 'hcm:employee:offboard'),
 ('HR_MANAGER', 'hcm:read'),
 ('HR_MANAGER', 'hcm:employee:write'),
 ('EMPLOYEE', 'hcm:read');

INSERT INTO app_user (id, username, password_hash, display_name, status) VALUES
 ('u_hradmin',   'hradmin',   '$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '韩梅梅', 'ACTIVE'),
 ('u_hrmanager', 'hrmanager', '$2b$10$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu', '王强', 'ACTIVE');

INSERT INTO tenant_membership (user_id, tenant_id, tenant_name, roles) VALUES
 ('u_hradmin',   'tnt_demo', '丰麟云创示范集团', 'HR_ADMIN'),
 ('u_hrmanager', 'tnt_demo', '丰麟云创示范集团', 'HR_MANAGER');
