-- 教育主数据（EDU-V01 前置）：校区、学期、年级。
-- 课程（edu_course）与班级（edu_class）已在 V4 建模，本迁移只补三类缺失主数据，
-- 并为演示租户 tnt_demo 写入可演示数据（真实 HTTP 冒烟与前端联调使用）。
-- PostgreSQL 行级安全见 db/postgresql/V101__edu_master_rls.sql。

CREATE TABLE edu_campus (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    campus_no     VARCHAR(32)  NOT NULL,
    name          VARCHAR(128) NOT NULL,
    city          VARCHAR(64),
    address       VARCHAR(200),
    contact_name  VARCHAR(64),
    contact_phone VARCHAR(32),
    status        VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_campus_no ON edu_campus (tenant_id, campus_no);
CREATE INDEX idx_edu_campus_status ON edu_campus (tenant_id, status);

CREATE TABLE edu_semester (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    term         VARCHAR(16)  NOT NULL,
    name         VARCHAR(64)  NOT NULL,
    school_year  VARCHAR(9)   NOT NULL,
    start_date   DATE         NOT NULL,
    end_date     DATE         NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    is_current   BOOLEAN      NOT NULL,
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_semester_term ON edu_semester (tenant_id, term);
CREATE INDEX idx_edu_semester_year ON edu_semester (tenant_id, school_year, status);

CREATE TABLE edu_grade (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    grade_code  VARCHAR(16)  NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    level       VARCHAR(32)  NOT NULL,
    entry_year  INTEGER      NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_grade_code ON edu_grade (tenant_id, grade_code, level);
CREATE INDEX idx_edu_grade_query ON edu_grade (tenant_id, level, status);

-- ---------------------------------------------------------------- 演示租户种子（tnt_demo）

INSERT INTO edu_campus (id, tenant_id, campus_no, name, city, address, contact_name,
    contact_phone, status, created_at, updated_at) VALUES
 ('cmp_demo_001', 'tnt_demo', 'CMP-0001', '丰麟示范学院·浦东校区', '上海', '浦东新区学海路 100 号',
  '周老师', '021-60001001', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('cmp_demo_002', 'tnt_demo', 'CMP-0002', '丰麟示范学院·松江校区', '上海', '松江区文汇路 200 号',
  '吴老师', '021-60001002', 'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_semester (id, tenant_id, term, name, school_year, start_date, end_date, status,
    is_current, created_at, updated_at) VALUES
 ('sem_demo_001', 'tnt_demo', '2026-2027-1', '2026-2027 学年第一学期', '2026-2027',
  DATE '2026-08-25', DATE '2027-01-15', 'ACTIVE', TRUE,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('sem_demo_002', 'tnt_demo', '2026-2027-2', '2026-2027 学年第二学期', '2026-2027',
  DATE '2027-02-20', DATE '2027-07-10', 'PLANNED', FALSE,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_grade (id, tenant_id, grade_code, name, level, entry_year, status,
    created_at, updated_at) VALUES
 ('grd_demo_2024', 'tnt_demo', '2024', '2024 级', 'HIGHER_VOCATIONAL', 2024, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('grd_demo_2025', 'tnt_demo', '2025', '2025 级', 'HIGHER_VOCATIONAL', 2025, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('grd_demo_2026', 'tnt_demo', '2026', '2026 级', 'HIGHER_VOCATIONAL', 2026, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_course (id, tenant_id, course_code, name, credits, total_hours, theory_hours,
    practice_hours, course_type, assessment_type, department_id, is_active, remark, version,
    created_by, created_at, updated_at) VALUES
 ('crs_demo_001', 'tnt_demo', 'CRS-0001', '大数据平台搭建与运维', 4.0, 64, 40, 24, 'REQUIRED',
  'EXAM', 'dep_info', TRUE, '演示课程', 0, 'seed',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('crs_demo_002', 'tnt_demo', 'CRS-0002', '数据分析与可视化', 3.0, 48, 32, 16, 'ELECTIVE',
  'CHECK', 'dep_info', TRUE, '演示课程', 0, 'seed',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_class (id, tenant_id, class_no, class_name, class_type, term, course_id,
    teaching_plan_id, teacher_id, teacher_name, campus_id, department_id, major_code, grade,
    capacity, student_count, status, publish_status, head_teacher_id, version, created_by,
    created_at, updated_at) VALUES
 ('cls_demo_001', 'tnt_demo', 'CLS2026001', '2026 级大数据技术 1 班', 'ADMIN',
  '2026-2027-1', NULL, NULL, '李老师', '李老师', 'cmp_demo_001', 'dep_info', '510201',
  '2026', 50, 0, 'OPEN', 'DRAFT', '李老师', 0, 'seed',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

-- ---------------------------------------------------------------- 测试租户种子（tnt_edu）
-- 与 EduTestSupport.CAMPUS/CAMPUS_OTHER 对齐，便于主数据测试直接校验越权与分页。

INSERT INTO edu_campus (id, tenant_id, campus_no, name, city, address, contact_name,
    contact_phone, status, created_at, updated_at) VALUES
 ('cmp_main', 'tnt_edu', 'CMP-EDU-01', '教育测试主校区', '杭州', '西湖区文一西路 1 号',
  '测试联系人', '0571-60002001', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('cmp_other', 'tnt_edu', 'CMP-EDU-02', '教育测试分校区', '宁波', '鄞州区学府路 2 号',
  '测试联系人', '0574-60002002', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_semester (id, tenant_id, term, name, school_year, start_date, end_date, status,
    is_current, created_at, updated_at) VALUES
 ('sem_edu_001', 'tnt_edu', '2026-2027-1', '2026-2027 学年第一学期', '2026-2027',
  DATE '2026-08-25', DATE '2027-01-15', 'ACTIVE', TRUE,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('sem_edu_002', 'tnt_edu', '2025-2026-2', '2025-2026 学年第二学期', '2025-2026',
  DATE '2026-02-20', DATE '2026-07-10', 'CLOSED', FALSE,
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_grade (id, tenant_id, grade_code, name, level, entry_year, status,
    created_at, updated_at) VALUES
 ('grd_edu_2025', 'tnt_edu', '2025', '2025 级', 'HIGHER_VOCATIONAL', 2025, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('grd_edu_2026', 'tnt_edu', '2026', '2026 级', 'HIGHER_VOCATIONAL', 2026, 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');
