-- 平台三员角色（系统管理员 / 安全管理员 / 审计管理员），与既有 PLATFORM_ADMIN 解耦。
-- 权限点按"最小必要 + 相互制约"划分：
--   SYSTEM_ADMIN   仅用户与授权（账号、启停、角色授予）
--   SECURITY_ADMIN 仅密钥与策略（KMS 轮换、安全策略配置）
--   SECURITY_AUDITOR 仅审计查询/导出/锚定校验（无任何业务写权限）
-- 互斥关系由 PlatformRolePolicy 在登录与接口两层强制。

INSERT INTO role_permission (role, permission) VALUES
 ('SYSTEM_ADMIN', 'admin.console.users'),
 ('SYSTEM_ADMIN', 'admin.user.read'),
 ('SYSTEM_ADMIN', 'admin.user.write'),
 ('SYSTEM_ADMIN', 'admin.role.grant'),
 ('SECURITY_ADMIN', 'admin.console.security'),
 ('SECURITY_ADMIN', 'admin.policy.read'),
 ('SECURITY_ADMIN', 'admin.policy.write'),
 ('SECURITY_ADMIN', 'admin.kms.read'),
 ('SECURITY_ADMIN', 'admin.kms.rotate'),
 ('SECURITY_AUDITOR', 'admin.console.audit'),
 ('SECURITY_AUDITOR', 'admin.audit.read'),
 ('SECURITY_AUDITOR', 'audit.read'),
 ('SECURITY_AUDITOR', 'audit.export'),
 ('SECURITY_AUDITOR', 'audit.anchor.read'),
 ('SECURITY_AUDITOR', 'audit.anchor.run');

-- 平台安全策略（密钥与策略控制台的可视化配置项，变更全部写审计）。
CREATE TABLE platform_security_policy (
    policy_key   VARCHAR(64)  PRIMARY KEY,
    policy_value VARCHAR(256) NOT NULL,
    description  VARCHAR(256),
    updated_at   TIMESTAMP    NOT NULL,
    updated_by   VARCHAR(64)
);

INSERT INTO platform_security_policy (policy_key, policy_value, description, updated_at) VALUES
 ('mfa.required.for.platform.admins', 'true', '平台三员登录管理端强制动态口令', CURRENT_TIMESTAMP),
 ('session.ttl.seconds', '1800', '管理端访问令牌有效期（秒）', CURRENT_TIMESTAMP),
 ('audit.anchor.required', 'true', '要求日终审计锚定', CURRENT_TIMESTAMP),
 ('password.min.length', '12', '口令最小长度', CURRENT_TIMESTAMP);
