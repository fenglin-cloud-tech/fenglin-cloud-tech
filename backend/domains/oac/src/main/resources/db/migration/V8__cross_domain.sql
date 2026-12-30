-- P5 跨域闭环（OAC → EAM）：
-- 行政报修工单转 EAM 工单；资产领用转 EAM 资产领用，并保留 EAM 单据号回写。

ALTER TABLE oac_admin_ticket ADD COLUMN eam_work_order_id VARCHAR(40);
ALTER TABLE oac_admin_ticket ADD COLUMN eam_work_order_no VARCHAR(40);
ALTER TABLE oac_admin_ticket ADD COLUMN eam_sync_status VARCHAR(16);

CREATE TABLE oac_admin_asset_issue (
    id             VARCHAR(40) PRIMARY KEY,
    tenant_id      VARCHAR(32) NOT NULL,
    source_ref     VARCHAR(80) NOT NULL,
    asset_id       VARCHAR(40) NOT NULL,
    asset_no       VARCHAR(40),
    department_id  VARCHAR(40),
    custodian_id   VARCHAR(64),
    custodian_name VARCHAR(64),
    status         VARCHAR(16) NOT NULL,
    eam_issue_id   VARCHAR(40),
    remark         VARCHAR(500),
    created_at     TIMESTAMP   NOT NULL,
    updated_at     TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_oac_asset_issue_source ON oac_admin_asset_issue (tenant_id, source_ref);
