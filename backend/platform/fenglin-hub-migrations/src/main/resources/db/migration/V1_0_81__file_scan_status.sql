-- B5 文件治理：病毒扫描状态字段。外部扫描服务未接入，状态由人工标记维护。

SET search_path TO fenglin_hub, public;

ALTER TABLE hub_file
    ADD COLUMN virus_scan_status VARCHAR(16) NOT NULL DEFAULT 'UNSCANNED',
    ADD COLUMN virus_scanned_at TIMESTAMPTZ;

UPDATE hub_file
   SET virus_scan_status = 'CLEAN',
       virus_scanned_at = updated_at
 WHERE virus_scanned = 1;

ALTER TABLE hub_file
    ADD CONSTRAINT ck_hub_file_scan_status
    CHECK (virus_scan_status IN ('UNSCANNED', 'CLEAN', 'INFECTED', 'SKIPPED'));

CREATE INDEX idx_file_scan_status ON hub_file (tenant_id, virus_scan_status, created_at);
