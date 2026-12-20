-- 锚定表只追加：与应用层约束一致，禁止 UPDATE/DELETE/TRUNCATE。
-- 与 V101__audit_immutable.sql 使用相同的守卫函数模式（PostgreSQL 专属）。

CREATE OR REPLACE FUNCTION audit_anchor_forbid_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION '审计锚定表只允许追加（% 被拒绝）', TG_OP;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_audit_anchor_no_update ON audit_anchor;
CREATE TRIGGER trg_audit_anchor_no_update
    BEFORE UPDATE ON audit_anchor
    FOR EACH ROW EXECUTE FUNCTION audit_anchor_forbid_mutation();

DROP TRIGGER IF EXISTS trg_audit_anchor_no_delete ON audit_anchor;
CREATE TRIGGER trg_audit_anchor_no_delete
    BEFORE DELETE ON audit_anchor
    FOR EACH ROW EXECUTE FUNCTION audit_anchor_forbid_mutation();

DROP TRIGGER IF EXISTS trg_audit_anchor_no_truncate ON audit_anchor;
CREATE TRIGGER trg_audit_anchor_no_truncate
    BEFORE TRUNCATE ON audit_anchor
    FOR EACH STATEMENT EXECUTE FUNCTION audit_anchor_forbid_mutation();
