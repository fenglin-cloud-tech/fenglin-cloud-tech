-- P5 跨域闭环（EAM）：
-- OAC 报修工单 → EAM 工单；OAC 资产领用 → EAM 资产领用。
-- 均以来源业务键幂等，重复投递不重复建单/领用。

ALTER TABLE eam_facility_work_order ADD COLUMN source_type VARCHAR(24);
ALTER TABLE eam_facility_work_order ADD COLUMN source_ref VARCHAR(80);

CREATE UNIQUE INDEX uk_eam_work_order_source
    ON eam_facility_work_order (tenant_id, source_type, source_ref);

CREATE TABLE eam_external_issue (
    id             VARCHAR(40) PRIMARY KEY,
    tenant_id      VARCHAR(32) NOT NULL,
    source_type    VARCHAR(24) NOT NULL,
    source_ref     VARCHAR(80) NOT NULL,
    asset_id       VARCHAR(40) NOT NULL,
    custodian_id   VARCHAR(64),
    custodian_name VARCHAR(64),
    status         VARCHAR(16) NOT NULL,
    created_at     TIMESTAMP   NOT NULL,
    updated_at     TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_eam_external_issue_source
    ON eam_external_issue (tenant_id, source_type, source_ref);
