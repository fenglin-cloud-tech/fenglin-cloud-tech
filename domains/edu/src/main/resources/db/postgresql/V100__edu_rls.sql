-- PostgreSQL 行级安全：教育域（EDU-V03/V02/V01）与教育收费（FIN-V02 扩展）按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与平台其他域一致。

ALTER TABLE edu_admission_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_admission_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_admission_plan_tenant ON edu_admission_plan;
CREATE POLICY p_edu_admission_plan_tenant ON edu_admission_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_application ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_application FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_application_tenant ON edu_application;
CREATE POLICY p_edu_application_tenant ON edu_application
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_application_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_application_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_application_log_tenant ON edu_application_log;
CREATE POLICY p_edu_application_log_tenant ON edu_application_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_admission_exam ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_admission_exam FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_admission_exam_tenant ON edu_admission_exam;
CREATE POLICY p_edu_admission_exam_tenant ON edu_admission_exam
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_offer ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_offer FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_offer_tenant ON edu_offer;
CREATE POLICY p_edu_offer_tenant ON edu_offer
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_enrollment ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_enrollment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_enrollment_tenant ON edu_enrollment;
CREATE POLICY p_edu_enrollment_tenant ON edu_enrollment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_student ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_student FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_student_tenant ON edu_student;
CREATE POLICY p_edu_student_tenant ON edu_student
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_student_status ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_student_status FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_student_status_tenant ON edu_student_status;
CREATE POLICY p_edu_student_status_tenant ON edu_student_status
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_status_change ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_status_change FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_status_change_tenant ON edu_status_change;
CREATE POLICY p_edu_status_change_tenant ON edu_status_change
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_graduation ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_graduation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_graduation_tenant ON edu_graduation;
CREATE POLICY p_edu_graduation_tenant ON edu_graduation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_course ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_course FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_course_tenant ON edu_course;
CREATE POLICY p_edu_course_tenant ON edu_course
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_teaching_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_teaching_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_teaching_plan_tenant ON edu_teaching_plan;
CREATE POLICY p_edu_teaching_plan_tenant ON edu_teaching_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_class ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_class FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_class_tenant ON edu_class;
CREATE POLICY p_edu_class_tenant ON edu_class
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_class_member ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_class_member FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_class_member_tenant ON edu_class_member;
CREATE POLICY p_edu_class_member_tenant ON edu_class_member
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_schedule ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_schedule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_schedule_tenant ON edu_schedule;
CREATE POLICY p_edu_schedule_tenant ON edu_schedule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_schedule_conflict ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_schedule_conflict FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_schedule_conflict_tenant ON edu_schedule_conflict;
CREATE POLICY p_edu_schedule_conflict_tenant ON edu_schedule_conflict
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_schedule_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_schedule_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_schedule_log_tenant ON edu_schedule_log;
CREATE POLICY p_edu_schedule_log_tenant ON edu_schedule_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_exam ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_exam FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_exam_tenant ON edu_exam;
CREATE POLICY p_edu_exam_tenant ON edu_exam
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_fee_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_fee_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_fee_item_tenant ON fin_edu_fee_item;
CREATE POLICY p_fin_edu_fee_item_tenant ON fin_edu_fee_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_bill ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_bill FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_bill_tenant ON fin_edu_bill;
CREATE POLICY p_fin_edu_bill_tenant ON fin_edu_bill
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_bill_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_bill_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_bill_line_tenant ON fin_edu_bill_line;
CREATE POLICY p_fin_edu_bill_line_tenant ON fin_edu_bill_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_payment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_payment_tenant ON fin_edu_payment;
CREATE POLICY p_fin_edu_payment_tenant ON fin_edu_payment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_refund ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_refund FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_refund_tenant ON fin_edu_refund;
CREATE POLICY p_fin_edu_refund_tenant ON fin_edu_refund
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_reduction ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_reduction FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_reduction_tenant ON fin_edu_reduction;
CREATE POLICY p_fin_edu_reduction_tenant ON fin_edu_reduction
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_refund_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_refund_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_refund_log_tenant ON fin_edu_refund_log;
CREATE POLICY p_fin_edu_refund_log_tenant ON fin_edu_refund_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_bill_batch ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_bill_batch FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_bill_batch_tenant ON fin_edu_bill_batch;
CREATE POLICY p_fin_edu_bill_batch_tenant ON fin_edu_bill_batch
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_edu_invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_edu_invoice FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_edu_invoice_tenant ON fin_edu_invoice;
CREATE POLICY p_fin_edu_invoice_tenant ON fin_edu_invoice
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE outbox_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE outbox_event FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_outbox_event_tenant ON outbox_event;
CREATE POLICY p_outbox_event_tenant ON outbox_event
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_sequence ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_sequence FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_sequence_tenant ON edu_sequence;
CREATE POLICY p_edu_sequence_tenant ON edu_sequence
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_idempotency ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_idempotency FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_idempotency_tenant ON edu_idempotency;
CREATE POLICY p_edu_idempotency_tenant ON edu_idempotency
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
