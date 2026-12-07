-- 云才考勤排班：班次、排班计划、考勤规则，并给日打卡记录补充排班快照。
-- 设计约定：
--   1) 班次与规则按租户配置，编码在租户内唯一（软删除后可复用）；
--   2) 员工一天最多一条排班，唯一索引兜底；
--   3) 打卡记录保存排班快照 scheduled_start/scheduled_end，跨天班次仍归属排班当日；
--   4) RLS、审计列与 updated_at 触发器沿用既有范式。
SET search_path TO fenglin_talent, public;

CREATE TABLE talent_work_shift (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    code varchar(32) NOT NULL,
    name varchar(64) NOT NULL,
    work_start time NOT NULL,
    work_end time NOT NULL,
    cross_day smallint NOT NULL DEFAULT 0,
    break_minutes int NOT NULL DEFAULT 0,
    late_grace_minutes int NOT NULL DEFAULT 0,
    early_grace_minutes int NOT NULL DEFAULT 0,
    status varchar(16) NOT NULL DEFAULT 'ACTIVE',
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);

COMMENT ON TABLE talent_work_shift IS '考勤班次（上下班时间、跨天、休息与宽限分钟）';
COMMENT ON COLUMN talent_work_shift.cross_day IS '是否跨天：1 表示下班时间落在排班次日';
COMMENT ON COLUMN talent_work_shift.break_minutes IS '班次内休息时长（分钟），计算工时时扣减';
COMMENT ON COLUMN talent_work_shift.late_grace_minutes IS '迟到宽限分钟，宽限内不计迟到';
COMMENT ON COLUMN talent_work_shift.early_grace_minutes IS '早退宽限分钟，宽限内不计早退';
COMMENT ON COLUMN talent_work_shift.status IS '状态：ACTIVE/INACTIVE';

CREATE UNIQUE INDEX uk_work_shift_code ON talent_work_shift (tenant_id, code) WHERE deleted = 0;

CREATE TABLE talent_shift_assignment (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    employee_id bigint NOT NULL,
    shift_id bigint NOT NULL,
    schedule_date date NOT NULL,
    dept_id bigint,
    status varchar(16) NOT NULL DEFAULT 'PLANNED',
    remark varchar(500),
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);

COMMENT ON TABLE talent_shift_assignment IS '员工排班计划（一人一天一条）';
COMMENT ON COLUMN talent_shift_assignment.status IS '排班状态：PLANNED/CANCELED';
COMMENT ON COLUMN talent_shift_assignment.dept_id IS '排班时所属部门快照';

CREATE UNIQUE INDEX uk_shift_assignment ON talent_shift_assignment (tenant_id, employee_id, schedule_date)
    WHERE deleted = 0;
CREATE INDEX idx_shift_assignment_day ON talent_shift_assignment (tenant_id, schedule_date);
CREATE INDEX idx_shift_assignment_shift ON talent_shift_assignment (tenant_id, shift_id, schedule_date);

CREATE TABLE talent_attendance_rule (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    code varchar(32) NOT NULL,
    name varchar(64) NOT NULL,
    standard_work_minutes int NOT NULL DEFAULT 480,
    late_grace_minutes int NOT NULL DEFAULT 0,
    early_grace_minutes int NOT NULL DEFAULT 0,
    missing_card_policy varchar(16) NOT NULL DEFAULT 'EXCEPTION',
    makeup_limit_monthly int NOT NULL DEFAULT 3,
    effective_from date,
    effective_to date,
    status varchar(16) NOT NULL DEFAULT 'ACTIVE',
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);

COMMENT ON TABLE talent_attendance_rule IS '租户考勤规则（标准工时、宽限、缺卡策略与补卡次数）';
COMMENT ON COLUMN talent_attendance_rule.standard_work_minutes IS '标准日工时（分钟）';
COMMENT ON COLUMN talent_attendance_rule.missing_card_policy IS '缺卡策略：EXCEPTION 记异常 / ABSENT 记缺勤';
COMMENT ON COLUMN talent_attendance_rule.makeup_limit_monthly IS '每人每月补卡次数上限';
COMMENT ON COLUMN talent_attendance_rule.status IS '状态：ACTIVE/INACTIVE';

CREATE UNIQUE INDEX uk_attendance_rule_code ON talent_attendance_rule (tenant_id, code) WHERE deleted = 0;
CREATE INDEX idx_attendance_rule_effective ON talent_attendance_rule (tenant_id, effective_from, effective_to);

ALTER TABLE talent_attendance_record ADD COLUMN IF NOT EXISTS shift_id bigint;
ALTER TABLE talent_attendance_record ADD COLUMN IF NOT EXISTS rule_id bigint;
ALTER TABLE talent_attendance_record ADD COLUMN IF NOT EXISTS scheduled_start timestamptz;
ALTER TABLE talent_attendance_record ADD COLUMN IF NOT EXISTS scheduled_end timestamptz;

COMMENT ON COLUMN talent_attendance_record.shift_id IS '打卡时的班次快照';
COMMENT ON COLUMN talent_attendance_record.rule_id IS '打卡时生效的考勤规则快照';
COMMENT ON COLUMN talent_attendance_record.scheduled_start IS '按排班计算的上应到时间';
COMMENT ON COLUMN talent_attendance_record.scheduled_end IS '按排班计算的下应退时间（跨天为次日的时刻）';

CREATE INDEX IF NOT EXISTS idx_att_shift_day ON talent_attendance_record (tenant_id, shift_id, work_date);

ALTER TABLE talent_work_shift ENABLE ROW LEVEL SECURITY;
ALTER TABLE talent_work_shift FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_talent_work_shift_tenant ON talent_work_shift;
CREATE POLICY p_talent_work_shift_tenant ON talent_work_shift
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

ALTER TABLE talent_shift_assignment ENABLE ROW LEVEL SECURITY;
ALTER TABLE talent_shift_assignment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_talent_shift_assignment_tenant ON talent_shift_assignment;
CREATE POLICY p_talent_shift_assignment_tenant ON talent_shift_assignment
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

ALTER TABLE talent_attendance_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE talent_attendance_rule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_talent_attendance_rule_tenant ON talent_attendance_rule;
CREATE POLICY p_talent_attendance_rule_tenant ON talent_attendance_rule
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

DROP TRIGGER IF EXISTS trg_talent_work_shift_updated ON talent_work_shift;
CREATE TRIGGER trg_talent_work_shift_updated BEFORE UPDATE ON talent_work_shift
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

DROP TRIGGER IF EXISTS trg_talent_shift_assignment_updated ON talent_shift_assignment;
CREATE TRIGGER trg_talent_shift_assignment_updated BEFORE UPDATE ON talent_shift_assignment
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

DROP TRIGGER IF EXISTS trg_talent_attendance_rule_updated ON talent_attendance_rule;
CREATE TRIGGER trg_talent_attendance_rule_updated BEFORE UPDATE ON talent_attendance_rule
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE, DELETE ON talent_work_shift, talent_shift_assignment, talent_attendance_rule
    TO fl_talent_app;
