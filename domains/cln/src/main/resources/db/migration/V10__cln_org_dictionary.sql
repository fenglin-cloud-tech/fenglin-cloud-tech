-- 医疗门诊组织字典：院区（cln_campus）与科室（cln_department）。
-- 挂号单与号源只存 campus_id / department_id，此前没有名称来源，前端挂号列表与号源看板
-- 只能显示 ID 或空串。本迁移补两张只读字典表，并为演示租户写入种子；
-- 业务表仍以 id 引用，不建外键，未登记的院区/科室由查询侧回退显示原始 ID。

CREATE TABLE cln_campus (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_cln_campus_code ON cln_campus (tenant_id, code);

CREATE TABLE cln_department (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    campus_id   VARCHAR(40),
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_cln_department_code ON cln_department (tenant_id, code);

-- ---------------------------------------------------------------- 演示租户种子（tnt_demo）
-- cmp_xh / dep_internal 与 ClnTestSupport 常量对齐，测试与演示共用同一套组织字典。

INSERT INTO cln_campus (id, tenant_id, code, name, status, created_at, updated_at) VALUES
 ('cmp_xh', 'tnt_demo', 'CMP-XH', '丰麟示范医院·徐汇院区', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('cmp_demo_001', 'tnt_demo', 'CMP-ZY', '丰麟示范医院·总院', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO cln_department (id, tenant_id, code, name, campus_id, status, created_at, updated_at)
VALUES
 ('dep_internal', 'tnt_demo', 'DEP-INT', '内科', 'cmp_xh', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dep_surgery', 'tnt_demo', 'DEP-SUR', '外科', 'cmp_xh', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dep_pediatrics', 'tnt_demo', 'DEP-PED', '儿科', 'cmp_demo_001', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('dep_info', 'tnt_demo', 'DEP-INF', '信息科', 'cmp_xh', 'ACTIVE',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');
