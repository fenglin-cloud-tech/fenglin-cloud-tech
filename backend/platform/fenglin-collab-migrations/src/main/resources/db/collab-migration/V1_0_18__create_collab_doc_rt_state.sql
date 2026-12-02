-- COL-07 二期批次 3：Yjs 协同状态持久化
--
-- 设计要点：
-- 1) 只新增两张表，不改动 collab_document / collab_document_version / collab_doc_image。
-- 2) collab_doc_state 每文档一份最新完整 Yjs 状态；collab_doc_update 保存状态快照之后的增量，
--    由 collab-rt 按 seq 顺序回放，并在写回后按保留策略回收。
-- 3) 状态与增量均以 Base64 文本密文存储（AAD 绑定租户与表名），数据库不回填任何明文。
-- 4) 本迁移幂等：重复执行不会报错；正常发布由 Flyway 只执行一次。
-- 5) 回滚：DROP TABLE IF EXISTS fenglin_collab.collab_doc_update, fenglin_collab.collab_doc_state;
SET search_path TO fenglin_collab, public;

CREATE TABLE IF NOT EXISTS collab_doc_state (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    document_id uuid NOT NULL,
    state_cipher text NOT NULL,
    state_hash char(64),
    state_bytes bigint NOT NULL,
    last_seq bigint NOT NULL DEFAULT 0,
    created_by bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT uk_doc_state UNIQUE (tenant_id, document_id),
    CONSTRAINT ck_doc_state_bytes CHECK (state_bytes > 0 AND state_bytes <= 4 * 1024 * 1024),
    CONSTRAINT ck_doc_state_seq CHECK (last_seq >= 0)
);

CREATE TABLE IF NOT EXISTS collab_doc_update (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    document_id uuid NOT NULL,
    seq bigint NOT NULL,
    update_cipher text NOT NULL,
    update_bytes int NOT NULL,
    author_id bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT uk_doc_update_seq UNIQUE (tenant_id, document_id, seq),
    CONSTRAINT ck_doc_update_bytes CHECK (update_bytes > 0 AND update_bytes <= 1024 * 1024),
    CONSTRAINT ck_doc_update_seq CHECK (seq > 0)
);

CREATE INDEX IF NOT EXISTS idx_doc_update_doc_seq ON collab_doc_update (tenant_id, document_id, seq);
CREATE INDEX IF NOT EXISTS idx_doc_update_created ON collab_doc_update (tenant_id, document_id, created_at);

ALTER TABLE collab_doc_state ENABLE ROW LEVEL SECURITY;
ALTER TABLE collab_doc_state FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_collab_doc_state_tenant ON collab_doc_state;
CREATE POLICY p_collab_doc_state_tenant ON collab_doc_state
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

ALTER TABLE collab_doc_update ENABLE ROW LEVEL SECURITY;
ALTER TABLE collab_doc_update FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_collab_doc_update_tenant ON collab_doc_update;
CREATE POLICY p_collab_doc_update_tenant ON collab_doc_update
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

DROP TRIGGER IF EXISTS trg_collab_doc_state_updated ON collab_doc_state;
CREATE TRIGGER trg_collab_doc_state_updated BEFORE UPDATE ON collab_doc_state
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE, DELETE ON collab_doc_state TO fl_collab_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON collab_doc_update TO fl_collab_app;

COMMENT ON TABLE collab_doc_state IS
    'COL-07 二期：每文档一份最新 Yjs 状态（Base64 明文经 AES-256-GCM 加密），用于协同服务重启恢复';
COMMENT ON COLUMN collab_doc_state.state_cipher IS
    'AAD = tenantId:collab_doc_state:state；明文为 Y.encodeStateAsUpdate 的 Base64';
COMMENT ON TABLE collab_doc_update IS
    'COL-07 二期：Yjs 增量（状态快照之后、尚未合并的 update），按 seq 顺序回放';
COMMENT ON COLUMN collab_doc_update.update_cipher IS
    'AAD = tenantId:collab_doc_update:update；明文为单次 Y.encodeStateAsUpdate 增量的 Base64';
