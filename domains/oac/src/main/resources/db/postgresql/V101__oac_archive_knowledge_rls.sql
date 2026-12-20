-- PostgreSQL 行级安全：档案与知识库全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与 V100__oac_rls.sql 保持一致。

ALTER TABLE oac_archive_category ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_archive_category FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_archive_category_tenant ON oac_archive_category;
CREATE POLICY p_oac_archive_category_tenant ON oac_archive_category
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_archive_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_archive_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_archive_record_tenant ON oac_archive_record;
CREATE POLICY p_oac_archive_record_tenant ON oac_archive_record
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_archive_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_archive_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_archive_version_tenant ON oac_archive_version;
CREATE POLICY p_oac_archive_version_tenant ON oac_archive_version
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_archive_borrow ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_archive_borrow FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_archive_borrow_tenant ON oac_archive_borrow;
CREATE POLICY p_oac_archive_borrow_tenant ON oac_archive_borrow
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_archive_access_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_archive_access_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_archive_access_log_tenant ON oac_archive_access_log;
CREATE POLICY p_oac_archive_access_log_tenant ON oac_archive_access_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_knowledge_space ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_knowledge_space FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_knowledge_space_tenant ON oac_knowledge_space;
CREATE POLICY p_oac_knowledge_space_tenant ON oac_knowledge_space
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_knowledge_category ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_knowledge_category FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_knowledge_category_tenant ON oac_knowledge_category;
CREATE POLICY p_oac_knowledge_category_tenant ON oac_knowledge_category
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_knowledge_article ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_knowledge_article FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_knowledge_article_tenant ON oac_knowledge_article;
CREATE POLICY p_oac_knowledge_article_tenant ON oac_knowledge_article
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_knowledge_article_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_knowledge_article_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_knowledge_article_version_tenant ON oac_knowledge_article_version;
CREATE POLICY p_oac_knowledge_article_version_tenant ON oac_knowledge_article_version
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_knowledge_comment ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_knowledge_comment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_knowledge_comment_tenant ON oac_knowledge_comment;
CREATE POLICY p_oac_knowledge_comment_tenant ON oac_knowledge_comment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
