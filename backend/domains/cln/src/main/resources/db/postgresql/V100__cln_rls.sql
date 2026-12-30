-- PostgreSQL 行级安全：临床域（CLN）与医疗收费/医保扩展表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与平台其他域一致。

ALTER TABLE cln_patient ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_patient FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_patient_tenant ON cln_patient;
CREATE POLICY p_cln_patient_tenant ON cln_patient
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_patient_identifier ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_patient_identifier FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_patient_identifier_tenant ON cln_patient_identifier;
CREATE POLICY p_cln_patient_identifier_tenant ON cln_patient_identifier
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_patient_merge_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_patient_merge_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_patient_merge_log_tenant ON cln_patient_merge_log;
CREATE POLICY p_cln_patient_merge_log_tenant ON cln_patient_merge_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_patient_split_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_patient_split_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_patient_split_log_tenant ON cln_patient_split_log;
CREATE POLICY p_cln_patient_split_log_tenant ON cln_patient_split_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_schedule_slot ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_schedule_slot FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_schedule_slot_tenant ON cln_schedule_slot;
CREATE POLICY p_cln_schedule_slot_tenant ON cln_schedule_slot
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_registration ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_registration FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_registration_tenant ON cln_registration;
CREATE POLICY p_cln_registration_tenant ON cln_registration
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_registration_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_registration_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_registration_log_tenant ON cln_registration_log;
CREATE POLICY p_cln_registration_log_tenant ON cln_registration_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_visit ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_visit FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_visit_tenant ON cln_visit;
CREATE POLICY p_cln_visit_tenant ON cln_visit
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_queue_ticket ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_queue_ticket FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_queue_ticket_tenant ON cln_queue_ticket;
CREATE POLICY p_cln_queue_ticket_tenant ON cln_queue_ticket
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_triage_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_triage_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_triage_record_tenant ON cln_triage_record;
CREATE POLICY p_cln_triage_record_tenant ON cln_triage_record
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_visit_transfer ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_visit_transfer FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_visit_transfer_tenant ON cln_visit_transfer;
CREATE POLICY p_cln_visit_transfer_tenant ON cln_visit_transfer
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_order_tenant ON cln_order;
CREATE POLICY p_cln_order_tenant ON cln_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_order_execution ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_order_execution FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_order_execution_tenant ON cln_order_execution;
CREATE POLICY p_cln_order_execution_tenant ON cln_order_execution
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_emr_document ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_emr_document FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_emr_document_tenant ON cln_emr_document;
CREATE POLICY p_cln_emr_document_tenant ON cln_emr_document
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_emr_document_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_emr_document_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_emr_document_version_tenant ON cln_emr_document_version;
CREATE POLICY p_cln_emr_document_version_tenant ON cln_emr_document_version
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_emr_template ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_emr_template FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_emr_template_tenant ON cln_emr_template;
CREATE POLICY p_cln_emr_template_tenant ON cln_emr_template
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_prescription ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_prescription FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_prescription_tenant ON cln_prescription;
CREATE POLICY p_cln_prescription_tenant ON cln_prescription
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_prescription_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_prescription_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_prescription_item_tenant ON cln_prescription_item;
CREATE POLICY p_cln_prescription_item_tenant ON cln_prescription_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_lis_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_lis_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_lis_request_tenant ON cln_lis_request;
CREATE POLICY p_cln_lis_request_tenant ON cln_lis_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_lis_result ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_lis_result FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_lis_result_tenant ON cln_lis_result;
CREATE POLICY p_cln_lis_result_tenant ON cln_lis_result
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_pacs_study ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_pacs_study FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_pacs_study_tenant ON cln_pacs_study;
CREATE POLICY p_cln_pacs_study_tenant ON cln_pacs_study
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE cln_pacs_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE cln_pacs_report FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_cln_pacs_report_tenant ON cln_pacs_report;
CREATE POLICY p_cln_pacs_report_tenant ON cln_pacs_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_item_tenant ON fin_med_item;
CREATE POLICY p_fin_med_item_tenant ON fin_med_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_item_price ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_item_price FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_item_price_tenant ON fin_med_item_price;
CREATE POLICY p_fin_med_item_price_tenant ON fin_med_item_price
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_charge ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_charge FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_charge_tenant ON fin_med_charge;
CREATE POLICY p_fin_med_charge_tenant ON fin_med_charge
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_charge_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_charge_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_charge_line_tenant ON fin_med_charge_line;
CREATE POLICY p_fin_med_charge_line_tenant ON fin_med_charge_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_payment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_payment_tenant ON fin_med_payment;
CREATE POLICY p_fin_med_payment_tenant ON fin_med_payment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_refund ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_refund FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_refund_tenant ON fin_med_refund;
CREATE POLICY p_fin_med_refund_tenant ON fin_med_refund
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_day_close ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_day_close FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_day_close_tenant ON fin_med_day_close;
CREATE POLICY p_fin_med_day_close_tenant ON fin_med_day_close
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_insurance_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_insurance_catalog FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_insurance_catalog_tenant ON fin_med_insurance_catalog;
CREATE POLICY p_fin_med_insurance_catalog_tenant ON fin_med_insurance_catalog
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_settlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_settlement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_settlement_tenant ON fin_med_settlement;
CREATE POLICY p_fin_med_settlement_tenant ON fin_med_settlement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_settlement_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_settlement_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_settlement_line_tenant ON fin_med_settlement_line;
CREATE POLICY p_fin_med_settlement_line_tenant ON fin_med_settlement_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_claim ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_claim FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_claim_tenant ON fin_med_claim;
CREATE POLICY p_fin_med_claim_tenant ON fin_med_claim
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_claim_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_claim_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_claim_line_tenant ON fin_med_claim_line;
CREATE POLICY p_fin_med_claim_line_tenant ON fin_med_claim_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_receipt ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_receipt FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_receipt_tenant ON fin_med_receipt;
CREATE POLICY p_fin_med_receipt_tenant ON fin_med_receipt
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_recon_diff ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_recon_diff FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_recon_diff_tenant ON fin_med_recon_diff;
CREATE POLICY p_fin_med_recon_diff_tenant ON fin_med_recon_diff
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_med_drg_group ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_med_drg_group FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_med_drg_group_tenant ON fin_med_drg_group;
CREATE POLICY p_fin_med_drg_group_tenant ON fin_med_drg_group
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
