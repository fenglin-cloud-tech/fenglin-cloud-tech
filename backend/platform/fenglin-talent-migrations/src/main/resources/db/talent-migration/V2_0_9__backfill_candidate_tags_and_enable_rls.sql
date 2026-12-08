-- 云才 TAL-11：回填既有候选人 jsonb 标签为租户标签，再启用 RLS。
-- 说明：
--   1) 先回填后启用 RLS，避免迁移账号受行级安全策略影响；
--   2) 回填按 (tenant_id, 标签文本) 去重，id 由 tenant_id + 标签的 MD5 前缀稳定生成，
--      ON CONFLICT DO NOTHING 保证重复执行幂等；
--   3) 平台内置标签 scope = PLATFORM 由触发器兜底禁止改删，RLS 的 WITH CHECK 亦不允许写入 tenant_id=0。
SET search_path TO fenglin_talent, public;

WITH candidate_tags AS (
    SELECT c.tenant_id AS tenant_id,
           left(btrim(e #>> '{}'), 64) AS tag
    FROM talent_candidate c
    CROSS JOIN LATERAL jsonb_array_elements(
        CASE WHEN jsonb_typeof(c.tags) = 'array' THEN c.tags ELSE '[]'::jsonb END) e
    WHERE c.deleted = 0
      AND jsonb_typeof(e) = 'string'
      AND btrim(e #>> '{}') <> ''
    GROUP BY 1, 2
)
INSERT INTO talent_candidate_tag
    (id, tenant_id, code, name, scope, status, sort_no, created_by, created_at)
SELECT ('x' || substr(md5(tenant_id::text || ':' || tag), 1, 15))::bit(60)::bigint,
       tenant_id, tag, tag, 'TENANT', 'ACTIVE', 0, 0, now()
FROM candidate_tags
ON CONFLICT DO NOTHING;

ALTER TABLE talent_candidate_tag ENABLE ROW LEVEL SECURITY;
ALTER TABLE talent_candidate_tag FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_talent_candidate_tag_tenant ON talent_candidate_tag;
CREATE POLICY p_talent_candidate_tag_tenant ON talent_candidate_tag
    USING (tenant_id = current_tenant_id() OR tenant_id = 0)
    WITH CHECK (tenant_id = current_tenant_id());

-- 平台内置标签只读：即便 RLS 的 USING 允许读取 tenant_id=0，也不允许改删。
CREATE OR REPLACE FUNCTION protect_platform_candidate_tag() RETURNS trigger AS $$
BEGIN
    IF OLD.scope = 'PLATFORM' THEN
        RAISE EXCEPTION '平台内置候选人标签只读';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_candidate_tag_platform_readonly ON talent_candidate_tag;
CREATE TRIGGER trg_candidate_tag_platform_readonly BEFORE UPDATE OR DELETE ON talent_candidate_tag
    FOR EACH ROW EXECUTE FUNCTION protect_platform_candidate_tag();

DROP TRIGGER IF EXISTS trg_talent_candidate_tag_updated ON talent_candidate_tag;
CREATE TRIGGER trg_talent_candidate_tag_updated BEFORE UPDATE ON talent_candidate_tag
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE, DELETE ON talent_candidate_tag TO fl_talent_app;
