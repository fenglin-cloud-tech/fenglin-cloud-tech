-- PLAT-12-C：云协租户 DEK
-- 云协此前以服务密钥 + 租户 ID 派生哈希盐，未落库；本表补齐租户 DEK 与盐，支持逐租户销毁。
SET search_path TO fenglin_collab, public;

CREATE TABLE collab_tenant_key (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    key_version int NOT NULL,
    dek_cipher text NOT NULL,
    tenant_salt varchar(128) NOT NULL,
    key_status varchar(16) NOT NULL,
    rotate_at timestamptz,
    key_id varchar(128),
    wrapped_by varchar(64),
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);

COMMENT ON TABLE collab_tenant_key IS '租户数据密钥（DEK 密文 + 租户盐，销毁 DEK 即不可解密）';
COMMENT ON COLUMN collab_tenant_key.key_status IS '状态：ACTIVE/ROTATED/DISABLED';
COMMENT ON COLUMN collab_tenant_key.tenant_salt IS '租户哈希盐，由服务密钥与租户 ID 确定性派生，保持历史哈希可比';

CREATE UNIQUE INDEX uk_collab_tenant_key ON collab_tenant_key (tenant_id) WHERE deleted = 0;

ALTER TABLE collab_tenant_key ENABLE ROW LEVEL SECURITY;
ALTER TABLE collab_tenant_key FORCE ROW LEVEL SECURITY;
CREATE POLICY p_collab_tenant_key_tenant ON collab_tenant_key
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

GRANT SELECT, INSERT, UPDATE, DELETE ON collab_tenant_key TO fl_collab_app;
