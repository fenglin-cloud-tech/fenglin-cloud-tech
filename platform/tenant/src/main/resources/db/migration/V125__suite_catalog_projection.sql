-- 套件目录投影（fl_mid_tenant）：从 fl_mid_suite 同步的只读副本，
-- 保证安装链路不跨库调用（设计 any-01 §2.1、§8 V125）。

CREATE TABLE suite_catalog_projection (
    suite_code         VARCHAR(32)     NOT NULL,
    version            VARCHAR(32)     NOT NULL,
    manifest_json      VARCHAR(2000000) NOT NULL,
    config_schema_json VARCHAR(2000000),
    checksum           VARCHAR(64)     NOT NULL,
    signature_key_id   VARCHAR(64),
    status             VARCHAR(16)     NOT NULL,
    replacement        VARCHAR(64),
    synced_at          TIMESTAMP       NOT NULL,
    PRIMARY KEY (suite_code, version)
);

CREATE INDEX idx_scp_status ON suite_catalog_projection (status);
