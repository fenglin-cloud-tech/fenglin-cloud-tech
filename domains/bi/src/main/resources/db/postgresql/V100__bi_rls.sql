-- PostgreSQL 行级安全：数据域全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与平台其他域一致。

ALTER TABLE bi_dataset ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_dataset FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_dataset_tenant ON bi_dataset;
CREATE POLICY p_bi_dataset_tenant ON bi_dataset
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_dataset_field ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_dataset_field FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_dataset_field_tenant ON bi_dataset_field;
CREATE POLICY p_bi_dataset_field_tenant ON bi_dataset_field
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_dataset_row ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_dataset_row FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_dataset_row_tenant ON bi_dataset_row;
CREATE POLICY p_bi_dataset_row_tenant ON bi_dataset_row
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_semantic_model ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_semantic_model FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_semantic_model_tenant ON bi_semantic_model;
CREATE POLICY p_bi_semantic_model_tenant ON bi_semantic_model
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_report FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_report_tenant ON bi_report;
CREATE POLICY p_bi_report_tenant ON bi_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_report_schedule ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_report_schedule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_report_schedule_tenant ON bi_report_schedule;
CREATE POLICY p_bi_report_schedule_tenant ON bi_report_schedule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_report_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_report_run FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_report_run_tenant ON bi_report_run;
CREATE POLICY p_bi_report_run_tenant ON bi_report_run
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_dashboard ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_dashboard FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_dashboard_tenant ON bi_dashboard;
CREATE POLICY p_bi_dashboard_tenant ON bi_dashboard
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_dashboard_widget ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_dashboard_widget FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_dashboard_widget_tenant ON bi_dashboard_widget;
CREATE POLICY p_bi_dashboard_widget_tenant ON bi_dashboard_widget
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_dashboard_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_dashboard_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_dashboard_version_tenant ON bi_dashboard_version;
CREATE POLICY p_bi_dashboard_version_tenant ON bi_dashboard_version
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_metric ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_metric FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_metric_tenant ON bi_metric;
CREATE POLICY p_bi_metric_tenant ON bi_metric
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_metric_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_metric_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_metric_version_tenant ON bi_metric_version;
CREATE POLICY p_bi_metric_version_tenant ON bi_metric_version
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_metric_lineage ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_metric_lineage FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_metric_lineage_tenant ON bi_metric_lineage;
CREATE POLICY p_bi_metric_lineage_tenant ON bi_metric_lineage
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_data_asset ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_data_asset FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_data_asset_tenant ON bi_data_asset;
CREATE POLICY p_bi_data_asset_tenant ON bi_data_asset
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_quality_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_quality_rule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_quality_rule_tenant ON bi_quality_rule;
CREATE POLICY p_bi_quality_rule_tenant ON bi_quality_rule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_quality_check ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_quality_check FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_quality_check_tenant ON bi_quality_check;
CREATE POLICY p_bi_quality_check_tenant ON bi_quality_check
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_glossary_term ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_glossary_term FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_glossary_term_tenant ON bi_glossary_term;
CREATE POLICY p_bi_glossary_term_tenant ON bi_glossary_term
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE bi_metric_projection ENABLE ROW LEVEL SECURITY;
ALTER TABLE bi_metric_projection FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bi_metric_projection_tenant ON bi_metric_projection;
CREATE POLICY p_bi_metric_projection_tenant ON bi_metric_projection
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
