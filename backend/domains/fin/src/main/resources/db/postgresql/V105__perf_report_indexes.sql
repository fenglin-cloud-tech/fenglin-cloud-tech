-- 门禁 4：财务读 SLO 索引
--
-- 背景（docs/perf/10 §4.3）：50 VU 下 /api/fin/reports/balance-sheet P95 704ms，
-- 100/200 VU 尾延迟 13s。根因之一是报表聚合与凭证列表在 2 万凭证 / 4 万分录规模下
-- 需要顺序扫描；V104 已有 (tenant_id,status)、(tenant_id,voucher_date) 与分录覆盖索引，
-- 这里补「按期间聚合」与「数据版本探测」两类访问路径。

-- 报表聚合：WHERE tenant_id=? AND status='POSTED' AND period_no BETWEEN ? AND ?
CREATE INDEX IF NOT EXISTS idx_fin_voucher_tenant_status_period
    ON fin_voucher (tenant_id, status, period_no);

-- 余额缓存版本探测：SELECT MAX(updated_at) WHERE tenant_id=?
CREATE INDEX IF NOT EXISTS idx_fin_voucher_tenant_updated
    ON fin_voucher (tenant_id, updated_at);

-- 明细账：按科目 + 期间取分录，并只回表取凭证号/日期
CREATE INDEX IF NOT EXISTS idx_fin_line_tenant_account
    ON fin_voucher_line (tenant_id, account_id) INCLUDE (voucher_id, debit_amount, credit_amount);
