-- OPEN-06 二期 P2-1：MFA（TOTP）绑定、登录二步挑战与恢复码。
-- 复用 hub_account.mfa_secret_enc（AES-256-GCM，AAD=tenant_id:hub_account:mfa_secret_enc）；
-- 恢复码只存 HMAC-SHA-256 哈希，不存明文，不提供 DELETE 授权（软删）。
-- 回滚：
--   DROP TABLE hub_auth_mfa_recovery_code;
--   DROP TABLE hub_auth_mfa_challenge;
--   ALTER TABLE hub_account DROP CONSTRAINT ck_hub_account_mfa_fail_count,
--     DROP COLUMN mfa_recovery_generated_at, DROP COLUMN mfa_locked_until,
--     DROP COLUMN mfa_fail_count, DROP COLUMN mfa_last_step, DROP COLUMN mfa_confirmed_at;
--   DELETE FROM hub_role_permission WHERE permission_code='tenant:iam:user:mfa:reset';
--   DELETE FROM hub_permission WHERE code='tenant:iam:user:mfa:reset';

SET search_path TO fenglin_hub, public;

-- 1. hub_account：MFA 生命周期与失败锁定；mfa_secret_enc 已存在，继续复用。
ALTER TABLE hub_account
    ADD COLUMN mfa_confirmed_at          timestamptz,
    ADD COLUMN mfa_last_step             bigint,
    ADD COLUMN mfa_fail_count            integer NOT NULL DEFAULT 0,
    ADD COLUMN mfa_locked_until          timestamptz,
    ADD COLUMN mfa_recovery_generated_at timestamptz,
    ADD CONSTRAINT ck_hub_account_mfa_fail_count CHECK (mfa_fail_count >= 0);

-- 2. 登录二步挑战：5 分钟单次，最多 5 次失败；过期记录由清理任务删除。
CREATE TABLE hub_auth_mfa_challenge (
    id           bigint      PRIMARY KEY,
    tenant_id    bigint      NOT NULL,
    user_id      bigint      NOT NULL,
    challenge_id varchar(64) NOT NULL,
    client_type  varchar(16) NOT NULL,
    device_id    varchar(128),
    expires_at   timestamptz NOT NULL,
    consumed_at  timestamptz,
    fail_count   integer     NOT NULL DEFAULT 0,
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uk_hub_auth_mfa_challenge UNIQUE (challenge_id),
    CONSTRAINT ck_hub_auth_mfa_challenge_fail_count CHECK (fail_count >= 0)
);
CREATE INDEX idx_hub_auth_mfa_challenge_user
    ON hub_auth_mfa_challenge (tenant_id, user_id, expires_at);
CREATE INDEX idx_hub_auth_mfa_challenge_expire
    ON hub_auth_mfa_challenge (expires_at);

ALTER TABLE hub_auth_mfa_challenge ENABLE ROW LEVEL SECURITY;
CREATE POLICY p_hub_auth_mfa_challenge_tenant ON hub_auth_mfa_challenge
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());
CREATE POLICY p_hub_auth_mfa_challenge_platform ON hub_auth_mfa_challenge
    FOR ALL TO fl_platform_role USING (true) WITH CHECK (true);

GRANT SELECT, INSERT, UPDATE, DELETE ON hub_auth_mfa_challenge TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_auth_mfa_challenge IS 'MFA 登录二步挑战（OPEN-06 二期 P2-1）：单次、5 分钟、最多 5 次失败';

-- 3. 恢复码：10 个单次使用码，只存 HMAC-SHA-256 哈希。
CREATE TABLE hub_auth_mfa_recovery_code (
    id         bigint      PRIMARY KEY,
    tenant_id  bigint      NOT NULL,
    user_id    bigint      NOT NULL,
    batch_id   uuid        NOT NULL,
    code_hash  varchar(128) NOT NULL,
    used_at    timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    deleted    smallint    NOT NULL DEFAULT 0,
    version    integer     NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_hub_auth_mfa_recovery
    ON hub_auth_mfa_recovery_code (tenant_id, user_id, code_hash)
    WHERE deleted = 0;
CREATE INDEX idx_hub_auth_mfa_recovery_user
    ON hub_auth_mfa_recovery_code (tenant_id, user_id, used_at);
CREATE INDEX idx_hub_auth_mfa_recovery_batch
    ON hub_auth_mfa_recovery_code (batch_id);

ALTER TABLE hub_auth_mfa_recovery_code ENABLE ROW LEVEL SECURITY;
CREATE POLICY p_hub_auth_mfa_recovery_tenant ON hub_auth_mfa_recovery_code
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());
CREATE POLICY p_hub_auth_mfa_recovery_platform ON hub_auth_mfa_recovery_code
    FOR ALL TO fl_platform_role USING (true) WITH CHECK (true);

GRANT SELECT, INSERT, UPDATE ON hub_auth_mfa_recovery_code TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_auth_mfa_recovery_code IS 'MFA 单次恢复码（OPEN-06 二期 P2-1）：只存哈希，软删';

-- 4. 管理员重置普通用户 MFA 的权限点；授予存量 TENANT_ADMIN（新租户由 TenantService 自动授予非 platform:* 权限）。
INSERT INTO hub_permission (id, code, name, type, domain, sort, deleted)
SELECT COALESCE(max(id), 0) + 1, 'tenant:iam:user:mfa:reset', '重置用户 MFA', 'API', 'iam', 99, 0
  FROM hub_permission
ON CONFLICT (code) DO NOTHING;

INSERT INTO hub_role_permission
    (id, tenant_id, role_id, permission_code, created_at, updated_at, deleted, version)
SELECT base.max_id + ROW_NUMBER() OVER (ORDER BY r.tenant_id) AS id,
       r.tenant_id,
       r.id AS role_id,
       'tenant:iam:user:mfa:reset' AS permission_code,
       now(),
       now(),
       0,
       0
  FROM hub_role r
 CROSS JOIN (SELECT COALESCE(max(id), 0) AS max_id FROM hub_role_permission) base
 WHERE r.code = 'TENANT_ADMIN'
   AND r.deleted = 0
ON CONFLICT (tenant_id, role_id, permission_code) DO NOTHING;
