-- PLAT-12-B：租户 DEK 元数据
-- key_id 标识 DEK 自身（轮换追踪）；wrapped_by 标识包装该 DEK 的平台 KEK。
-- 历史行 wrapped_by 保持 NULL，表示包装 KEK 未知，解密时按 current/previous KEK 依次尝试。
SET search_path TO fenglin_talent, public;

ALTER TABLE talent_tenant_key ADD COLUMN IF NOT EXISTS key_id varchar(128);
ALTER TABLE talent_tenant_key ADD COLUMN IF NOT EXISTS wrapped_by varchar(64);

UPDATE talent_tenant_key
   SET key_id = 'dek-' || tenant_id || '-v' || key_version
 WHERE key_id IS NULL;

COMMENT ON COLUMN talent_tenant_key.key_id IS '数据密钥标识（DEK id），用于轮换追踪';
COMMENT ON COLUMN talent_tenant_key.wrapped_by IS '包装 DEK 的平台 KEK 标识；NULL 表示历史数据（KEK 未知）';
