-- 教务排课与考务（EDU-V01）：课程库、教学计划、行政班/教学班、排课、冲突记录、留痕、考试。
-- 周次交集无法用普通唯一键表达：唯一索引只兜底「周次区间完全相同」的极端场景，
-- ODD/EVEN/CUSTOM 一律展开周次集合后由事务内冲突检测判定。

CREATE TABLE edu_course (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    course_code     VARCHAR(32)   NOT NULL,
    name            VARCHAR(128)  NOT NULL,
    credits         DECIMAL(4,1)  NOT NULL,
    total_hours     INTEGER       NOT NULL,
    theory_hours    INTEGER       NOT NULL,
    practice_hours  INTEGER       NOT NULL,
    course_type     VARCHAR(16)   NOT NULL,
    assessment_type VARCHAR(16)   NOT NULL,
    department_id   VARCHAR(40)   NOT NULL,
    is_active       BOOLEAN       NOT NULL,
    remark          VARCHAR(500),
    version         INTEGER       NOT NULL,
    created_by      VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_edu_course_code ON edu_course (tenant_id, course_code);
CREATE INDEX idx_edu_course_query ON edu_course (tenant_id, department_id, course_type, is_active);

CREATE TABLE edu_teaching_plan (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    plan_no          VARCHAR(40)   NOT NULL,
    term             VARCHAR(16)   NOT NULL,
    school_year      VARCHAR(9)    NOT NULL,
    course_id        VARCHAR(40)   NOT NULL,
    department_id    VARCHAR(40)   NOT NULL,
    major_code       VARCHAR(32)   NOT NULL,
    grade            VARCHAR(8)    NOT NULL,
    credits          DECIMAL(4,1)  NOT NULL,
    total_hours      INTEGER       NOT NULL,
    weekly_hours     DECIMAL(4,1)  NOT NULL,
    start_week       INTEGER       NOT NULL,
    end_week         INTEGER       NOT NULL,
    week_pattern     VARCHAR(8)    NOT NULL,
    assessment_type  VARCHAR(16)   NOT NULL,
    teacher_id       VARCHAR(40),
    teacher_name     VARCHAR(64),
    status           VARCHAR(16)   NOT NULL,
    version          INTEGER       NOT NULL,
    created_by       VARCHAR(64),
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_edu_teaching_plan_no ON edu_teaching_plan (tenant_id, plan_no);
CREATE UNIQUE INDEX uk_edu_teaching_plan_unique
    ON edu_teaching_plan (tenant_id, term, major_code, grade, course_id);
CREATE INDEX idx_edu_teaching_plan_query
    ON edu_teaching_plan (tenant_id, term, status, department_id);

CREATE TABLE edu_class (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    class_no          VARCHAR(32)  NOT NULL,
    class_name        VARCHAR(128) NOT NULL,
    class_type        VARCHAR(16)  NOT NULL,
    term              VARCHAR(16)  NOT NULL,
    course_id         VARCHAR(40),
    teaching_plan_id  VARCHAR(40),
    teacher_id        VARCHAR(40),
    teacher_name      VARCHAR(64),
    campus_id         VARCHAR(40)  NOT NULL,
    department_id     VARCHAR(40)  NOT NULL,
    major_code        VARCHAR(32),
    grade             VARCHAR(8),
    capacity          INTEGER      NOT NULL,
    student_count     INTEGER      NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    publish_status    VARCHAR(16)  NOT NULL,
    head_teacher_id   VARCHAR(40),
    version           INTEGER      NOT NULL,
    created_by        VARCHAR(64),
    created_at        TIMESTAMP    NOT NULL,
    updated_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_class_no ON edu_class (tenant_id, class_no);
CREATE UNIQUE INDEX uk_edu_class_name ON edu_class (tenant_id, term, class_name);
CREATE INDEX idx_edu_class_query ON edu_class (tenant_id, term, class_type, campus_id, status);
CREATE INDEX idx_edu_class_teacher ON edu_class (tenant_id, teacher_id, term);

CREATE TABLE edu_class_member (
    id          VARCHAR(40) PRIMARY KEY,
    tenant_id   VARCHAR(32) NOT NULL,
    class_id    VARCHAR(40) NOT NULL,
    student_id  VARCHAR(40) NOT NULL,
    created_at  TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_edu_class_member ON edu_class_member (tenant_id, class_id, student_id);
CREATE INDEX idx_edu_class_member_student ON edu_class_member (tenant_id, student_id);

CREATE TABLE edu_schedule (
    id                    VARCHAR(40)  PRIMARY KEY,
    tenant_id             VARCHAR(32)  NOT NULL,
    schedule_no           VARCHAR(40)  NOT NULL,
    term                  VARCHAR(16)  NOT NULL,
    class_id              VARCHAR(40)  NOT NULL,
    course_id             VARCHAR(40)  NOT NULL,
    teacher_id            VARCHAR(40)  NOT NULL,
    teacher_name          VARCHAR(64),
    campus_id             VARCHAR(40)  NOT NULL,
    room_id               VARCHAR(40),
    room_name             VARCHAR(64),
    room_capacity         INTEGER,
    room_text             VARCHAR(128),
    weekday               SMALLINT     NOT NULL,
    period_start          SMALLINT     NOT NULL,
    period_end            SMALLINT     NOT NULL,
    week_start            SMALLINT     NOT NULL,
    week_end              SMALLINT     NOT NULL,
    week_pattern          VARCHAR(8)   NOT NULL,
    week_set              VARCHAR(256) NOT NULL,
    status                VARCHAR(16)  NOT NULL,
    conflict_status       VARCHAR(24)  NOT NULL,
    supersedes_schedule_id VARCHAR(40),
    superseded_by         VARCHAR(40),
    adjust_reason         VARCHAR(200),
    published_at          TIMESTAMP,
    -- 有效排课占位：DRAFT/PUBLISHED 为 'Y'，ADJUSTED/CANCELLED 释放
    active_token          VARCHAR(8),
    version               INTEGER      NOT NULL,
    created_by            VARCHAR(64),
    created_at            TIMESTAMP    NOT NULL,
    updated_at            TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_schedule_no ON edu_schedule (tenant_id, schedule_no);
-- 唯一索引按「显式周次集合」兜底同一时段完全重叠的排课：
-- 周次集合不同的 ODD/EVEN/CUSTOM 不会误判，真正的交集冲突由事务内检测判定。
CREATE UNIQUE INDEX uk_edu_schedule_teacher_slot
    ON edu_schedule (tenant_id, term, teacher_id, weekday, period_start, period_end, week_set,
                     active_token);
CREATE UNIQUE INDEX uk_edu_schedule_room_slot
    ON edu_schedule (tenant_id, term, room_id, weekday, period_start, period_end, week_set,
                     active_token);
CREATE INDEX idx_edu_schedule_class ON edu_schedule (tenant_id, term, class_id, weekday);
CREATE INDEX idx_edu_schedule_teacher ON edu_schedule (tenant_id, term, teacher_id, weekday);

CREATE TABLE edu_schedule_conflict (
    id                       VARCHAR(40)  PRIMARY KEY,
    tenant_id                VARCHAR(32)  NOT NULL,
    term                     VARCHAR(16)  NOT NULL,
    conflict_type            VARCHAR(16)  NOT NULL,
    schedule_id              VARCHAR(40)  NOT NULL,
    conflicting_schedule_id  VARCHAR(40),
    conflict_key             VARCHAR(128) NOT NULL,
    detail                   VARCHAR(4000),
    detected_at              TIMESTAMP    NOT NULL,
    resolution               VARCHAR(16)  NOT NULL,
    resolved_by              VARCHAR(64),
    resolved_at              TIMESTAMP
);

CREATE UNIQUE INDEX uk_edu_schedule_conflict
    ON edu_schedule_conflict (tenant_id, conflict_key, schedule_id);
CREATE INDEX idx_edu_schedule_conflict_query
    ON edu_schedule_conflict (tenant_id, term, resolution, detected_at);

CREATE TABLE edu_schedule_log (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    schedule_id       VARCHAR(40)  NOT NULL,
    action            VARCHAR(24)  NOT NULL,
    from_teacher_id   VARCHAR(40),
    to_teacher_id     VARCHAR(40),
    from_room_id      VARCHAR(40),
    to_room_id        VARCHAR(40),
    from_slot         VARCHAR(512),
    to_slot           VARCHAR(512),
    operator_id       VARCHAR(64),
    operator_name     VARCHAR(64),
    reason            VARCHAR(200),
    created_at        TIMESTAMP    NOT NULL
);

CREATE INDEX idx_edu_schedule_log_schedule
    ON edu_schedule_log (tenant_id, schedule_id, created_at);

CREATE TABLE edu_exam (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    exam_no           VARCHAR(40)  NOT NULL,
    term              VARCHAR(16)  NOT NULL,
    course_id         VARCHAR(40)  NOT NULL,
    class_id          VARCHAR(40)  NOT NULL,
    exam_type         VARCHAR(16)  NOT NULL,
    exam_date         DATE         NOT NULL,
    start_time        VARCHAR(8)   NOT NULL,
    end_time          VARCHAR(8)   NOT NULL,
    room_id           VARCHAR(40),
    room_text         VARCHAR(128) NOT NULL,
    invigilator_ids   VARCHAR(1000) NOT NULL,
    student_count     INTEGER      NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    version           INTEGER      NOT NULL,
    created_by        VARCHAR(64),
    created_at        TIMESTAMP    NOT NULL,
    updated_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_exam_no ON edu_exam (tenant_id, exam_no);
CREATE UNIQUE INDEX uk_edu_exam_room_slot
    ON edu_exam (tenant_id, term, room_id, exam_date, start_time);
CREATE INDEX idx_edu_exam_query ON edu_exam (tenant_id, term, exam_date, status);
CREATE INDEX idx_edu_exam_class ON edu_exam (tenant_id, class_id, exam_date);
