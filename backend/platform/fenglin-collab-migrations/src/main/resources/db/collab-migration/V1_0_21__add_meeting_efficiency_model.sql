-- B20 ONA 会议效率：会议参会人数与实际结束时间建模，ONA 配置增加人时成本系数
SET search_path TO fenglin_collab, public;

ALTER TABLE collab_meeting
    ADD COLUMN dept_id bigint,
    ADD COLUMN planned_attendee_count int NOT NULL DEFAULT 0,
    ADD COLUMN actual_end_at timestamptz;

ALTER TABLE collab_meeting
    ADD CONSTRAINT ck_meeting_planned_attendee CHECK (planned_attendee_count >= 0),
    ADD CONSTRAINT ck_meeting_actual_end CHECK (actual_end_at IS NULL OR actual_end_at >= start_at);

COMMENT ON COLUMN collab_meeting.dept_id IS '会议归属部门，用于 ONA 部门维度汇总';
COMMENT ON COLUMN collab_meeting.planned_attendee_count IS '计划参会人数（含组织者）';
COMMENT ON COLUMN collab_meeting.actual_end_at IS '实际结束时间；为空表示未采集，超时率仅统计已采集会议';

CREATE INDEX idx_meeting_dept_time ON collab_meeting (tenant_id, dept_id, start_at)
    WHERE deleted = 0;

-- 历史会议：归属部门可从会议室推断；计划参会人数保持 0（未知），不计入超额参会率分母
UPDATE collab_meeting m
SET dept_id = r.dept_id
FROM collab_meeting_room r
WHERE m.room_id = r.id AND m.dept_id IS NULL AND r.dept_id IS NOT NULL;

ALTER TABLE collab_ona_config
    ADD COLUMN cost_per_person_hour numeric(10, 2) NOT NULL DEFAULT 100.00;

COMMENT ON COLUMN collab_ona_config.cost_per_person_hour IS '会议成本人时系数（元/人时），替代代码内固定值';
