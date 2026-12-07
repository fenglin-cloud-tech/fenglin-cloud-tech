-- B24 会议状态流水：创建/结束/取消等状态变更全部留痕
SET search_path TO fenglin_collab, public;

CREATE TABLE collab_meeting_status_history (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    meeting_id uuid NOT NULL,
    from_status varchar(16),
    to_status varchar(16) NOT NULL,
    reason varchar(256),
    operator_id bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
COMMENT ON TABLE collab_meeting_status_history IS '会议状态变更流水（只追加，不更新）';
COMMENT ON COLUMN collab_meeting_status_history.from_status IS '变更前状态，创建时为空';

CREATE INDEX idx_meeting_status_history ON collab_meeting_status_history
    (tenant_id, meeting_id, created_at);

ALTER TABLE collab_meeting_status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE collab_meeting_status_history FORCE ROW LEVEL SECURITY;
CREATE POLICY p_collab_meeting_status_history_tenant ON collab_meeting_status_history
    USING (tenant_id = current_tenant_id())
    WITH CHECK (tenant_id = current_tenant_id());
GRANT SELECT, INSERT ON collab_meeting_status_history TO fl_collab_app;
