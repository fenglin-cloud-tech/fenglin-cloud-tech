-- P5 跨域闭环（SCM）：
-- C3 预留：记录已消耗数量与过期时间，按业务来源唯一，避免重复预占/重复出库；
-- 采购入库 → FIN 应付：收货单回写应付发票号，形成双向可核对链路。

-- 跨域预留键包含订单/行/阶段，放宽来源字段长度。
ALTER TABLE scm_stock_reservation ALTER COLUMN source_ref SET DATA TYPE VARCHAR(128);
ALTER TABLE scm_stock_movement ALTER COLUMN source_ref SET DATA TYPE VARCHAR(128);

ALTER TABLE scm_stock_reservation ADD COLUMN consumed_quantity DECIMAL(20, 4) NOT NULL DEFAULT 0;
ALTER TABLE scm_stock_reservation ADD COLUMN expires_at TIMESTAMP;

CREATE UNIQUE INDEX uk_scm_reservation_source
    ON scm_stock_reservation (tenant_id, source_type, source_ref);

ALTER TABLE scm_goods_receipt ADD COLUMN ap_invoice_id VARCHAR(40);
ALTER TABLE scm_goods_receipt ADD COLUMN ap_invoice_no VARCHAR(40);
ALTER TABLE scm_goods_receipt ADD COLUMN ap_sync_status VARCHAR(16);

CREATE INDEX idx_scm_receipt_ap ON scm_goods_receipt (tenant_id, ap_invoice_id);
