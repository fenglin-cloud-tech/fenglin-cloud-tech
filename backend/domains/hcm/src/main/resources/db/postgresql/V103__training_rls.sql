-- PostgreSQL 行级安全：培训与学习全部业务表按租户隔离（与业务层 tenant_id 条件双保险）。

ALTER TABLE trn_course ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_course FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_course_tenant ON trn_course;
CREATE POLICY p_trn_course_tenant ON trn_course
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_course_material ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_course_material FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_course_material_tenant ON trn_course_material;
CREATE POLICY p_trn_course_material_tenant ON trn_course_material
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_instructor ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_instructor FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_instructor_tenant ON trn_instructor;
CREATE POLICY p_trn_instructor_tenant ON trn_instructor
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_plan_tenant ON trn_plan;
CREATE POLICY p_trn_plan_tenant ON trn_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_session ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_session FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_session_tenant ON trn_session;
CREATE POLICY p_trn_session_tenant ON trn_session
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_enrollment ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_enrollment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_enrollment_tenant ON trn_enrollment;
CREATE POLICY p_trn_enrollment_tenant ON trn_enrollment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_attendance ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_attendance FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_attendance_tenant ON trn_attendance;
CREATE POLICY p_trn_attendance_tenant ON trn_attendance
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_question ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_question FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_question_tenant ON trn_question;
CREATE POLICY p_trn_question_tenant ON trn_question
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_exam ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_exam FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_exam_tenant ON trn_exam;
CREATE POLICY p_trn_exam_tenant ON trn_exam
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_exam_question ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_exam_question FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_exam_question_tenant ON trn_exam_question;
CREATE POLICY p_trn_exam_question_tenant ON trn_exam_question
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_exam_attempt ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_exam_attempt FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_exam_attempt_tenant ON trn_exam_attempt;
CREATE POLICY p_trn_exam_attempt_tenant ON trn_exam_attempt
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_certificate ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_certificate FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_certificate_tenant ON trn_certificate;
CREATE POLICY p_trn_certificate_tenant ON trn_certificate
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_record_tenant ON trn_record;
CREATE POLICY p_trn_record_tenant ON trn_record
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE trn_compliance_requirement ENABLE ROW LEVEL SECURITY;
ALTER TABLE trn_compliance_requirement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_trn_compliance_requirement_tenant ON trn_compliance_requirement;
CREATE POLICY p_trn_compliance_requirement_tenant ON trn_compliance_requirement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
