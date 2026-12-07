-- B15 文本助手历史与收藏：写作/摘要/翻译结果按用户留痕，支持收藏与软删除
SET search_path TO fenglin_intelligence, public;

CREATE TABLE ai_text_assistant_record (
    id bigint PRIMARY KEY,
    uuid uuid NOT NULL DEFAULT gen_random_uuid(),
    tenant_id bigint NOT NULL,
    host_product varchar(32),
    user_id bigint NOT NULL,
    mode varchar(16) NOT NULL,
    input_text text NOT NULL,
    output_text text NOT NULL,
    target_lang varchar(32),
    model_code varchar(64),
    token_in int,
    token_out int,
    degraded boolean NOT NULL DEFAULT false,
    favorite boolean NOT NULL DEFAULT false,
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);
COMMENT ON TABLE ai_text_assistant_record IS '文本助手历史记录（写作/摘要/翻译）';
COMMENT ON COLUMN ai_text_assistant_record.mode IS 'WRITE/SUMMARIZE/TRANSLATE';
COMMENT ON COLUMN ai_text_assistant_record.favorite IS '用户收藏标记';
COMMENT ON COLUMN ai_text_assistant_record.degraded IS '平台 AI 网关是否返回降级结果';

CREATE UNIQUE INDEX uk_ai_uuid_ai_text_assistant_record ON ai_text_assistant_record (uuid);
CREATE INDEX idx_text_record_user ON ai_text_assistant_record (tenant_id, user_id, favorite, created_at DESC)
    WHERE deleted = 0;
CREATE INDEX idx_text_record_mode ON ai_text_assistant_record (tenant_id, user_id, mode)
    WHERE deleted = 0;

ALTER TABLE ai_text_assistant_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_text_assistant_record FORCE ROW LEVEL SECURITY;
CREATE POLICY p_ai_ai_text_assistant_record_tenant ON ai_text_assistant_record
    USING (tenant_id = current_tenant_id())
    WITH CHECK (tenant_id = current_tenant_id());
GRANT SELECT, INSERT, UPDATE, DELETE ON ai_text_assistant_record TO fl_intelligence_app;

CREATE TRIGGER trg_ai_ai_text_assistant_record_updated BEFORE UPDATE ON ai_text_assistant_record
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
