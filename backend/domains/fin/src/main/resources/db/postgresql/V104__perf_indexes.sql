-- P3 性能：凭证列表状态汇总与排序索引
--
-- 背景（压测证据）：GET /api/fin/vouchers 每次请求执行
--   SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? [AND period_no = ?]
--   SELECT status, COUNT(*) FROM fin_voucher WHERE tenant_id = ? GROUP BY status
-- 20,000 凭证规模下为全表顺序扫描；列表排序 ORDER BY voucher_date DESC, voucher_no DESC
-- 仅命中 (tenant_id, voucher_date)，voucher_no 仍需二次排序。
CREATE INDEX IF NOT EXISTS idx_fin_voucher_tenant_status
    ON fin_voucher (tenant_id, status);
CREATE INDEX IF NOT EXISTS idx_fin_voucher_tenant_date_no
    ON fin_voucher (tenant_id, voucher_date DESC, voucher_no DESC);

-- 报表聚合走 Index Only Scan，避免逐凭证回表取金额
CREATE INDEX IF NOT EXISTS idx_fin_voucher_line_tenant_voucher_cover
    ON fin_voucher_line (tenant_id, voucher_id)
    INCLUDE (account_id, debit_amount, credit_amount);
