-- PostgreSQL 行级安全：招聘与人才、绩效与目标全部业务表按租户隔离（与业务层 tenant_id 条件双保险）。

ALTER TABLE rec_requisition ENABLE ROW LEVEL SECURITY;
ALTER TABLE rec_requisition FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_rec_requisition_tenant ON rec_requisition;
CREATE POLICY p_rec_requisition_tenant ON rec_requisition
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE rec_candidate ENABLE ROW LEVEL SECURITY;
ALTER TABLE rec_candidate FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_rec_candidate_tenant ON rec_candidate;
CREATE POLICY p_rec_candidate_tenant ON rec_candidate
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE rec_interview ENABLE ROW LEVEL SECURITY;
ALTER TABLE rec_interview FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_rec_interview_tenant ON rec_interview;
CREATE POLICY p_rec_interview_tenant ON rec_interview
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE rec_offer ENABLE ROW LEVEL SECURITY;
ALTER TABLE rec_offer FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_rec_offer_tenant ON rec_offer;
CREATE POLICY p_rec_offer_tenant ON rec_offer
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE perf_cycle ENABLE ROW LEVEL SECURITY;
ALTER TABLE perf_cycle FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_perf_cycle_tenant ON perf_cycle;
CREATE POLICY p_perf_cycle_tenant ON perf_cycle
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE perf_goal ENABLE ROW LEVEL SECURITY;
ALTER TABLE perf_goal FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_perf_goal_tenant ON perf_goal;
CREATE POLICY p_perf_goal_tenant ON perf_goal
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE perf_key_result ENABLE ROW LEVEL SECURITY;
ALTER TABLE perf_key_result FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_perf_key_result_tenant ON perf_key_result;
CREATE POLICY p_perf_key_result_tenant ON perf_key_result
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE perf_review ENABLE ROW LEVEL SECURITY;
ALTER TABLE perf_review FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_perf_review_tenant ON perf_review;
CREATE POLICY p_perf_review_tenant ON perf_review
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE perf_calibration ENABLE ROW LEVEL SECURITY;
ALTER TABLE perf_calibration FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_perf_calibration_tenant ON perf_calibration;
CREATE POLICY p_perf_calibration_tenant ON perf_calibration
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE perf_result ENABLE ROW LEVEL SECURITY;
ALTER TABLE perf_result FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_perf_result_tenant ON perf_result;
CREATE POLICY p_perf_result_tenant ON perf_result
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
