-- 读路径补齐（CLN-V03/FIN-V01a）：检验异常值标记列与列表筛选索引。
-- 说明：abnormal_count 在 LIS 结果回写时按 items_json 中 abnormalFlag<>'N' 统计并落库，
-- 使「仅看异常」筛选与分页总数在 SQL 层一次完成，避免加载全量 JSON 再过滤。

ALTER TABLE cln_lis_result ADD COLUMN abnormal_count INTEGER NOT NULL DEFAULT 0;

CREATE INDEX idx_cln_lis_result_patient ON cln_lis_result (tenant_id, patient_id, reported_at);
CREATE INDEX idx_cln_lis_result_visit ON cln_lis_result (tenant_id, visit_id, reported_at);
CREATE INDEX idx_cln_lis_result_abnormal
    ON cln_lis_result (tenant_id, abnormal_count, reported_at);

CREATE INDEX idx_cln_pacs_report_visit ON cln_pacs_report (tenant_id, visit_id, released_at);
CREATE INDEX idx_cln_pacs_report_released ON cln_pacs_report (tenant_id, released_at);

CREATE INDEX idx_cln_order_created ON cln_order (tenant_id, created_at);
CREATE INDEX idx_cln_visit_list ON cln_visit (tenant_id, department_id, status, started_at);
CREATE INDEX idx_cln_visit_doctor ON cln_visit (tenant_id, doctor_id, started_at);

CREATE INDEX idx_fin_med_refund_status ON fin_med_refund (tenant_id, status, created_at);
CREATE INDEX idx_fin_med_refund_created ON fin_med_refund (tenant_id, created_at);
