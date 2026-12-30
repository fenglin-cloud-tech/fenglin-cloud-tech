-- 教育组织主数据补齐：院系（edu_department）与专业（edu_major）。
-- 此前院系/专业只以 department_id / major_code 字符串散落在招生、学籍、教务、收费各表，
-- 前端 /api/edu/meta/options 无法拿到可选项，学籍、班级、招生计划表单因此为空。
-- 本迁移只补两类只读字典表并为演示/测试租户写入种子，业务表仍以 id/code 引用，不建外键。

CREATE TABLE edu_department (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    department_no VARCHAR(32)  NOT NULL,
    name          VARCHAR(128) NOT NULL,
    campus_id     VARCHAR(40),
    status        VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_department_no ON edu_department (tenant_id, department_no);
CREATE INDEX idx_edu_department_campus ON edu_department (tenant_id, campus_id, status);

CREATE TABLE edu_major (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    major_code    VARCHAR(32)  NOT NULL,
    name          VARCHAR(128) NOT NULL,
    department_id VARCHAR(40)  NOT NULL,
    level         VARCHAR(32)  NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_major_code ON edu_major (tenant_id, major_code);
CREATE INDEX idx_edu_major_department ON edu_major (tenant_id, department_id, status);

-- ---------------------------------------------------------------- 演示租户种子（tnt_demo）

INSERT INTO edu_department (id, tenant_id, department_no, name, campus_id, status,
    created_at, updated_at) VALUES
 ('dep_demo_info', 'tnt_demo', 'DEP-0001', '信息工程学院', 'cmp_demo_001', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dep_demo_biz', 'tnt_demo', 'DEP-0002', '财经管理学院', 'cmp_demo_001', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_major (id, tenant_id, major_code, name, department_id, level, status,
    created_at, updated_at) VALUES
 ('maj_demo_510201', 'tnt_demo', '510201', '大数据技术', 'dep_demo_info', 'HIGHER_VOCATIONAL',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('maj_demo_530302', 'tnt_demo', '530302', '大数据与会计', 'dep_demo_biz', 'HIGHER_VOCATIONAL',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

-- ---------------------------------------------------------------- 测试租户种子（tnt_edu）
-- 与 EduTestSupport.DEPT / MAJOR 对齐，主数据测试可直接校验选项返回。

INSERT INTO edu_department (id, tenant_id, department_no, name, campus_id, status,
    created_at, updated_at) VALUES
 ('dep_info', 'tnt_edu', 'DEP-EDU-01', '信息工程学院', 'cmp_main', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dep_other', 'tnt_edu', 'DEP-EDU-02', '机电工程学院', 'cmp_other', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO edu_major (id, tenant_id, major_code, name, department_id, level, status,
    created_at, updated_at) VALUES
 ('maj_edu_510201', 'tnt_edu', '510201', '大数据技术', 'dep_info', 'HIGHER_VOCATIONAL',
  'ACTIVE', TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');
