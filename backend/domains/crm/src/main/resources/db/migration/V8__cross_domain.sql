-- P5 跨域闭环（CRM）：
-- C1 FIN 发票/收款投影可重放：快照增加来源单据、事件与版本，并按来源唯一；
-- C2 客户 360 订单改为本域销售订单派生，清理 SCM 假订单种子；
-- C3 库存同步：记录分配版本用于 SCM 预留幂等键；
-- C4 财务联动：订单发票/回款保存 FIN 单据 ID；
-- C5 GRC 合同模式：记录 GRC 同步状态。

ALTER TABLE crm_account_invoice_snapshot ADD COLUMN source_id VARCHAR(64);
ALTER TABLE crm_account_invoice_snapshot ADD COLUMN source_event_id VARCHAR(40);
ALTER TABLE crm_account_invoice_snapshot ADD COLUMN source_revision INT NOT NULL DEFAULT 1;
ALTER TABLE crm_account_invoice_snapshot ADD COLUMN updated_at TIMESTAMP;
UPDATE crm_account_invoice_snapshot SET source_id = invoice_no, updated_at = synced_at;
CREATE UNIQUE INDEX uk_crm_invoice_snapshot_source
    ON crm_account_invoice_snapshot (tenant_id, source_system, source_id);

-- C2：SCM 不存在销售订单实体，删除来源标注为 SCM 的假订单快照。
DELETE FROM crm_account_order_snapshot WHERE source_system = 'SCM';

ALTER TABLE crm_sales_order ADD COLUMN allocate_revision INT NOT NULL DEFAULT 0;

ALTER TABLE crm_order_invoice ADD COLUMN fin_invoice_id VARCHAR(40);
ALTER TABLE crm_order_invoice ADD COLUMN source_event_id VARCHAR(40);
ALTER TABLE crm_order_payment ADD COLUMN fin_receipt_id VARCHAR(40);

ALTER TABLE crm_sales_contract ADD COLUMN grc_sync_status VARCHAR(24);

-- C1 收款核销投影幂等：同一 FIN 收款单对同一发票只累加一次。
CREATE TABLE crm_fin_receipt_application (
    tenant_id  VARCHAR(32)    NOT NULL,
    receipt_id VARCHAR(40)    NOT NULL,
    invoice_id VARCHAR(40)    NOT NULL,
    amount     DECIMAL(20, 2) NOT NULL,
    applied_at TIMESTAMP      NOT NULL,
    PRIMARY KEY (tenant_id, receipt_id, invoice_id)
);
