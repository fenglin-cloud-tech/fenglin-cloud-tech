-- 账号生命周期：一次性激活令牌、首次改密标记、令牌版本（停用/改密即时生效）。
--
-- token_version 写入 JWT 的 tv 声明；停用、改密、角色变更时自增，
-- 网关按 IAM 的 token-status 校验 tv 与账号状态，不再等待 30 分钟 TTL 自然过期。

ALTER TABLE app_user ADD COLUMN token_version INT NOT NULL DEFAULT 0;
ALTER TABLE app_user ADD COLUMN password_changed_at TIMESTAMP;
ALTER TABLE app_user ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE iam_activation_token (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id    VARCHAR(32) NOT NULL,
    expires_at TIMESTAMP   NOT NULL,
    used_at    TIMESTAMP,
    created_at TIMESTAMP   NOT NULL
);

CREATE INDEX idx_iam_activation_user ON iam_activation_token (user_id);
