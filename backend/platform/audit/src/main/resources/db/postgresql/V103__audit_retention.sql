-- 审计留存与归档（等保三级：审计记录保存不少于 6 个月，且不可被未预期删除）
--
-- 策略：热表 audit_event 保留 ≥180 天；更早数据经受控函数归档到 audit_event_archive，
--       归档批次写入 audit_archive_batch 作为可审计的操作记录。
-- 运维入口：scripts/compliance/audit-archive.sh（默认 7 个月前，支持 dry-run）。
--
-- 安全约束：
--   1) 归档边界必须早于 now() - 180 天，否则拒绝执行（防止误删留存期内数据）；
--   2) 函数 SECURITY DEFINER，仅在函数内部临时禁用 DELETE 触发器；
--   3) 执行权限不授予 PUBLIC，仅授予部署账号（存在时）。
--   4) 本文件位于 db/postgresql，仅 PostgreSQL profile 执行；H2 测试不加载。

CREATE TABLE IF NOT EXISTS audit_event_archive (LIKE audit_event INCLUDING DEFAULTS);

ALTER TABLE audit_event_archive ADD COLUMN archived_at TIMESTAMP NOT NULL DEFAULT now();
ALTER TABLE audit_event_archive ADD COLUMN archive_batch VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_audit_archive_tenant_time
    ON audit_event_archive (tenant_id, occurred_at);
CREATE INDEX IF NOT EXISTS idx_audit_archive_batch
    ON audit_event_archive (archive_batch);

CREATE TABLE IF NOT EXISTS audit_archive_batch (
    batch_id     VARCHAR(64) PRIMARY KEY,
    cutoff_at    TIMESTAMP   NOT NULL,
    rows_moved   INTEGER     NOT NULL,
    first_id     VARCHAR(40),
    last_id      VARCHAR(40),
    operator     VARCHAR(64) NOT NULL,
    created_at   TIMESTAMP   NOT NULL DEFAULT now()
);

-- 归档表同样只追加：禁止 UPDATE/DELETE/TRUNCATE
DROP TRIGGER IF EXISTS trg_audit_archive_no_update_delete ON audit_event_archive;
CREATE TRIGGER trg_audit_archive_no_update_delete
    BEFORE UPDATE OR DELETE ON audit_event_archive
    FOR EACH ROW
    EXECUTE FUNCTION fl_audit_event_append_only();

DROP TRIGGER IF EXISTS trg_audit_archive_no_truncate ON audit_event_archive;
CREATE TRIGGER trg_audit_archive_no_truncate
    BEFORE TRUNCATE ON audit_event_archive
    FOR EACH STATEMENT
    EXECUTE FUNCTION fl_audit_event_append_only();

CREATE OR REPLACE FUNCTION fl_audit_archive(
    p_cutoff   TIMESTAMP,
    p_batch    VARCHAR,
    p_operator VARCHAR
) RETURNS INTEGER
    LANGUAGE plpgsql
    SECURITY DEFINER
AS $$
DECLARE
    moved   INTEGER := 0;
    first_id VARCHAR(40);
    last_id  VARCHAR(40);
BEGIN
    IF p_cutoff IS NULL THEN
        RAISE EXCEPTION '归档边界不能为空';
    END IF;
    IF p_cutoff > now() - interval '180 days' THEN
        RAISE EXCEPTION '归档边界必须早于 180 天，当前 % 会破坏审计留存要求', p_cutoff
            USING ERRCODE = 'check_violation';
    END IF;

    SELECT id INTO first_id FROM audit_event
        WHERE occurred_at < p_cutoff ORDER BY occurred_at, id LIMIT 1;
    SELECT id INTO last_id FROM audit_event
        WHERE occurred_at < p_cutoff ORDER BY occurred_at DESC, id DESC LIMIT 1;

    INSERT INTO audit_event_archive (id, tenant_id, actor_id, actor_name, client_id, action,
        object_type, object_id, result, detail, request_id, ip, occurred_at,
        chain_scope, chain_seq, prev_hash, record_hash, archive_batch)
    SELECT id, tenant_id, actor_id, actor_name, client_id, action,
        object_type, object_id, result, detail, request_id, ip, occurred_at,
        chain_scope, chain_seq, prev_hash, record_hash, p_batch
    FROM audit_event WHERE occurred_at < p_cutoff;
    GET DIAGNOSTICS moved = ROW_COUNT;

    IF moved > 0 THEN
        ALTER TABLE audit_event DISABLE TRIGGER trg_audit_event_no_update_delete;
        DELETE FROM audit_event WHERE occurred_at < p_cutoff;
        ALTER TABLE audit_event ENABLE TRIGGER trg_audit_event_no_update_delete;
    END IF;

    INSERT INTO audit_archive_batch (batch_id, cutoff_at, rows_moved, first_id, last_id, operator)
    VALUES (p_batch, p_cutoff, moved, first_id, last_id, p_operator);

    RETURN moved;
END;
$$;

REVOKE ALL ON FUNCTION fl_audit_archive(TIMESTAMP, VARCHAR, VARCHAR) FROM PUBLIC;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'fenglin') THEN
        GRANT EXECUTE ON FUNCTION fl_audit_archive(TIMESTAMP, VARCHAR, VARCHAR) TO fenglin;
    END IF;
END;
$$;

COMMENT ON TABLE audit_event_archive IS
    '审计归档表（只追加）：承接超过 180 天的审计事件，供合规取证与容量治理。';
COMMENT ON FUNCTION fl_audit_archive(TIMESTAMP, VARCHAR, VARCHAR) IS
    '受控归档：仅允许归档早于 180 天的数据，记录批次与操作人。';
