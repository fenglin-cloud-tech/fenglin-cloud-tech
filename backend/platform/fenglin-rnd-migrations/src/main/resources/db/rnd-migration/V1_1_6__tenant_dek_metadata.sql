-- PLAT-12-C：云研租户 DEK 元数据
-- 存量 devops_tenant_key 只有哈希盐：补 DEK 密文列与轮换追踪字段，应用首次访问时原地生成并写回。
SET search_path TO fenglin_devops, public;

ALTER TABLE devops_tenant_key ADD COLUMN IF NOT EXISTS key_version int NOT NULL DEFAULT 1;
ALTER TABLE devops_tenant_key ADD COLUMN IF NOT EXISTS dek_cipher text;
ALTER TABLE devops_tenant_key ADD COLUMN IF NOT EXISTS key_status varchar(16) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE devops_tenant_key ADD COLUMN IF NOT EXISTS rotate_at timestamptz;
ALTER TABLE devops_tenant_key ADD COLUMN IF NOT EXISTS key_id varchar(128);
ALTER TABLE devops_tenant_key ADD COLUMN IF NOT EXISTS wrapped_by varchar(64);

UPDATE devops_tenant_key
   SET key_id = 'dek-' || tenant_id || '-v' || key_version
 WHERE key_id IS NULL;

COMMENT ON COLUMN devops_tenant_key.dek_cipher IS '租户 DEK 密文（平台 KEK 包装）；NULL 表示待应用首次访问时补齐';
COMMENT ON COLUMN devops_tenant_key.key_id IS '数据密钥标识（DEK id），用于轮换追踪';
COMMENT ON COLUMN devops_tenant_key.wrapped_by IS '包装 DEK 的平台 KEK 标识；NULL 表示历史数据（KEK 未知）';
