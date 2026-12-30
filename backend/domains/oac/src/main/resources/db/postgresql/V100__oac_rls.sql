-- PostgreSQL 行级安全：协同办公全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE oac_announcement_category ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_announcement_category FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_announcement_category_tenant ON oac_announcement_category;
CREATE POLICY p_oac_announcement_category_tenant ON oac_announcement_category
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_announcement ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_announcement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_announcement_tenant ON oac_announcement;
CREATE POLICY p_oac_announcement_tenant ON oac_announcement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_announcement_read ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_announcement_read FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_announcement_read_tenant ON oac_announcement_read;
CREATE POLICY p_oac_announcement_read_tenant ON oac_announcement_read
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_attachment ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_attachment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_attachment_tenant ON oac_attachment;
CREATE POLICY p_oac_attachment_tenant ON oac_attachment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_document_folder ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_document_folder FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_document_folder_tenant ON oac_document_folder;
CREATE POLICY p_oac_document_folder_tenant ON oac_document_folder
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_document ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_document FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_document_tenant ON oac_document;
CREATE POLICY p_oac_document_tenant ON oac_document
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_document_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_document_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_document_version_tenant ON oac_document_version;
CREATE POLICY p_oac_document_version_tenant ON oac_document_version
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_meeting_room ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_meeting_room FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_meeting_room_tenant ON oac_meeting_room;
CREATE POLICY p_oac_meeting_room_tenant ON oac_meeting_room
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_meeting ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_meeting FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_meeting_tenant ON oac_meeting;
CREATE POLICY p_oac_meeting_tenant ON oac_meeting
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_meeting_participant ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_meeting_participant FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_meeting_participant_tenant ON oac_meeting_participant;
CREATE POLICY p_oac_meeting_participant_tenant ON oac_meeting_participant
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_meeting_minutes ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_meeting_minutes FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_meeting_minutes_tenant ON oac_meeting_minutes;
CREATE POLICY p_oac_meeting_minutes_tenant ON oac_meeting_minutes
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_schedule ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_schedule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_schedule_tenant ON oac_schedule;
CREATE POLICY p_oac_schedule_tenant ON oac_schedule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_task FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_task_tenant ON oac_task;
CREATE POLICY p_oac_task_tenant ON oac_task
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_task_comment ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_task_comment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_task_comment_tenant ON oac_task_comment;
CREATE POLICY p_oac_task_comment_tenant ON oac_task_comment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
