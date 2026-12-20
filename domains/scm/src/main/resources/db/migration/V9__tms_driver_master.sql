-- 物流运输补充主数据：司机档案（SCM-TMS-01/02 派车与班次需要）。
-- 说明：司机资质、所属网点与联系方式此前散落在「司机班次」中，班次关闭后即无法复用；
-- 本表作为司机主数据，班次仍以 driver_id 引用。tenant_id 必带，PostgreSQL 由 V103 启用 RLS。

CREATE TABLE scm_tms_driver (
    id                     VARCHAR(40)  PRIMARY KEY,
    tenant_id              VARCHAR(32)  NOT NULL,
    driver_no              VARCHAR(32)  NOT NULL,
    name                   VARCHAR(64)  NOT NULL,
    phone                  VARCHAR(32),
    driver_license_no      VARCHAR(40),
    driver_license_type    VARCHAR(16),
    qualification_valid_to DATE,
    site_id                VARCHAR(40),
    carrier_id             VARCHAR(40),
    status                 VARCHAR(16)  NOT NULL,
    remark                 VARCHAR(500),
    created_at             TIMESTAMP    NOT NULL,
    updated_at             TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_driver_no ON scm_tms_driver (tenant_id, driver_no);
CREATE INDEX idx_scm_tms_driver_query ON scm_tms_driver (tenant_id, status, site_id);

INSERT INTO scm_tms_driver (id, tenant_id, driver_no, name, phone, driver_license_no,
    driver_license_type, qualification_valid_to, site_id, carrier_id, status, remark,
    created_at, updated_at) VALUES
 ('drv_demo_001', 'tnt_demo', 'DRV-0001', '张建国', '13800001001', '310101198501011234',
  'A2', DATE '2027-12-31', 'site_sh_01', 'car_demo_001', 'ACTIVE', '华东干线主力司机',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('drv_demo_002', 'tnt_demo', 'DRV-0002', '李海峰', '13800001002', '310101198702022345',
  'B2', DATE '2027-06-30', 'site_sh_01', 'car_demo_001', 'ACTIVE', '短驳与零担',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('drv_demo_003', 'tnt_demo', 'DRV-0003', '王瑞', '13800001003', '310101199003033456',
  'A1', DATE '2028-03-31', 'site_sz_01', 'car_demo_002', 'ACTIVE', '冷链与温控运输',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('drv_second_001', 'tnt_second', 'DRV-S001', '赵敏', '13800002001', '320101198804044567',
  'B1', DATE '2027-09-30', 'site_nj_01', NULL, 'ACTIVE', '第二演示租户司机',
  TIMESTAMP '2026-12-01 00:00:00', TIMESTAMP '2026-12-01 00:00:00');
