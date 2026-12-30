-- TMS 客户主数据（P3 复测：/api/scm/tms/meta 的 customers 为空，建单被拦「请选择接单网点与客户」）。
-- 此前客户只作为运单快照存在（scm_tms_order.customer_id/customer_name），
-- 新租户没有任何历史运单时客户下拉必然为空。本表补客户主数据，
-- source 区分来源：CRM（客户域同步）/ SCM（运输侧自建），供查询侧优先取 CRM。

CREATE TABLE scm_customer (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    code          VARCHAR(40)  NOT NULL,
    name          VARCHAR(128) NOT NULL,
    contact_name  VARCHAR(64),
    contact_phone VARCHAR(32),
    city          VARCHAR(64),
    source        VARCHAR(16)  NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    version       INT          NOT NULL DEFAULT 0,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_customer_code ON scm_customer (tenant_id, code);
CREATE INDEX idx_scm_customer_query ON scm_customer (tenant_id, status, source);

INSERT INTO scm_customer (id, tenant_id, code, name, contact_name, contact_phone, city,
    source, status, version, created_at, updated_at) VALUES
 ('cus_demo_001', 'tnt_demo', 'CUS-0001', '丰麟回归客户', '李经理', '13900001000', '上海',
  'CRM', 'ACTIVE', 0, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('cus_demo_002', 'tnt_demo', 'CUS-0002', '华东制造集团', '陈主管', '13900001002', '苏州',
  'CRM', 'ACTIVE', 0, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('cus_demo_003', 'tnt_demo', 'CUS-0003', '星河零售连锁', '周经理', '13900001003', '杭州',
  'SCM', 'ACTIVE', 0, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('cus_second_001', 'tnt_second', 'CUS-S001', '第二演示租户客户', '赵经理', '13900002001', '南京',
  'SCM', 'ACTIVE', 0, TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');
