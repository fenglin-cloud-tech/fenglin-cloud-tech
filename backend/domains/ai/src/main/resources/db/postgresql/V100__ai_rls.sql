-- PostgreSQL 行级安全：智能应用域全部业务表按租户隔离（ENABLE + FORCE）。
-- 与业务层 WHERE tenant_id = ? 形成双保险；OUTBOX 与消费幂等表为平台级基础设施，
-- 与其余域保持一致不启用租户策略。策略口径与平台其他域一致。

ALTER TABLE ai_model_profile ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_model_profile FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_model_profile_tenant ON ai_model_profile;
CREATE POLICY p_ai_model_profile_tenant ON ai_model_profile
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_observation ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_observation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_observation_tenant ON ai_observation;
CREATE POLICY p_ai_observation_tenant ON ai_observation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_forecast_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_forecast_run FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_forecast_run_tenant ON ai_forecast_run;
CREATE POLICY p_ai_forecast_run_tenant ON ai_forecast_run
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_forecast_point ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_forecast_point FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_forecast_point_tenant ON ai_forecast_point;
CREATE POLICY p_ai_forecast_point_tenant ON ai_forecast_point
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_risk_model ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_risk_model FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_risk_model_tenant ON ai_risk_model;
CREATE POLICY p_ai_risk_model_tenant ON ai_risk_model
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_churn_score ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_churn_score FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_churn_score_tenant ON ai_churn_score;
CREATE POLICY p_ai_churn_score_tenant ON ai_churn_score
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_anomaly_point ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_anomaly_point FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_anomaly_point_tenant ON ai_anomaly_point;
CREATE POLICY p_ai_anomaly_point_tenant ON ai_anomaly_point
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_risk_alert ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_risk_alert FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_risk_alert_tenant ON ai_risk_alert;
CREATE POLICY p_ai_risk_alert_tenant ON ai_risk_alert
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_review_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_review_rule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_review_rule_tenant ON ai_review_rule;
CREATE POLICY p_ai_review_rule_tenant ON ai_review_rule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_review_case ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_review_case FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_review_case_tenant ON ai_review_case;
CREATE POLICY p_ai_review_case_tenant ON ai_review_case
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_review_finding ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_review_finding FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_review_finding_tenant ON ai_review_finding;
CREATE POLICY p_ai_review_finding_tenant ON ai_review_finding
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_assistant_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_assistant_catalog FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_assistant_catalog_tenant ON ai_assistant_catalog;
CREATE POLICY p_ai_assistant_catalog_tenant ON ai_assistant_catalog
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_assistant_question ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_assistant_question FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_assistant_question_tenant ON ai_assistant_question;
CREATE POLICY p_ai_assistant_question_tenant ON ai_assistant_question
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_assistant_answer ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_assistant_answer FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_assistant_answer_tenant ON ai_assistant_answer;
CREATE POLICY p_ai_assistant_answer_tenant ON ai_assistant_answer
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE ai_metric_projection ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_metric_projection FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_ai_metric_projection_tenant ON ai_metric_projection;
CREATE POLICY p_ai_metric_projection_tenant ON ai_metric_projection
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
