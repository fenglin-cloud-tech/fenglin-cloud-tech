-- B21 文档检索：正文为密文不可全文索引，仅对标题与标签建立 simple 词典表达式 GIN 索引。
SET search_path TO fenglin_collab, public;

-- title 的 tsvector 可建表达式索引；tags 的 array_to_string 非 IMMUTABLE，只参与查询条件不建索引。
CREATE INDEX IF NOT EXISTS idx_collab_document_fts
    ON collab_document
    USING gin (to_tsvector('simple', coalesce(title, '')));

CREATE INDEX IF NOT EXISTS idx_collab_document_deleted
    ON collab_document (tenant_id, owner_id, deleted, updated_at DESC);
