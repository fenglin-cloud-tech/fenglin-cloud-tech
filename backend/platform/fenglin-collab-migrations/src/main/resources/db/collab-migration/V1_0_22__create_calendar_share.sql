-- B22 日历订阅/共享关系：按用户授予日历读写权限，或订阅到自己的日历列表
SET search_path TO fenglin_collab, public;

CREATE TABLE collab_calendar_share (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    calendar_id uuid NOT NULL REFERENCES collab_calendar (id),
    user_id bigint NOT NULL,
    permission varchar(8) NOT NULL DEFAULT 'READ',
    subscribed smallint NOT NULL DEFAULT 0,
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL DEFAULT now(),
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT ck_calendar_share_permission CHECK (permission IN ('READ', 'WRITE')),
    CONSTRAINT uk_calendar_share UNIQUE (tenant_id, calendar_id, user_id)
);
COMMENT ON TABLE collab_calendar_share IS '日历共享/订阅关系（按用户）';
COMMENT ON COLUMN collab_calendar_share.permission IS 'READ 只读 / WRITE 可在该日历创建日程';
COMMENT ON COLUMN collab_calendar_share.subscribed IS '1 表示用户主动订阅，出现在“我的日历”';

CREATE INDEX idx_calendar_share_user ON collab_calendar_share (tenant_id, user_id, calendar_id)
    WHERE deleted = 0;

ALTER TABLE collab_calendar_share ENABLE ROW LEVEL SECURITY;
ALTER TABLE collab_calendar_share FORCE ROW LEVEL SECURITY;
CREATE POLICY p_collab_calendar_share_tenant ON collab_calendar_share
    USING (tenant_id = current_tenant_id())
    WITH CHECK (tenant_id = current_tenant_id());
GRANT SELECT, INSERT, UPDATE, DELETE ON collab_calendar_share TO fl_collab_app;

CREATE TRIGGER trg_collab_calendar_share_updated BEFORE UPDATE ON collab_calendar_share
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
