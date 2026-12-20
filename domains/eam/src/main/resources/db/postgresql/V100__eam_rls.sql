-- PostgreSQL 行级安全：固定资产全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE eam_asset_category ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_asset_category FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_asset_category_tenant ON eam_asset_category;
CREATE POLICY p_eam_asset_category_tenant ON eam_asset_category
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_location ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_location FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_location_tenant ON eam_location;
CREATE POLICY p_eam_location_tenant ON eam_location
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_asset_source ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_asset_source FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_asset_source_tenant ON eam_asset_source;
CREATE POLICY p_eam_asset_source_tenant ON eam_asset_source
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_asset ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_asset FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_asset_tenant ON eam_asset;
CREATE POLICY p_eam_asset_tenant ON eam_asset
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_asset_accessory ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_asset_accessory FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_asset_accessory_tenant ON eam_asset_accessory;
CREATE POLICY p_eam_asset_accessory_tenant ON eam_asset_accessory
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_asset_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_asset_event FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_asset_event_tenant ON eam_asset_event;
CREATE POLICY p_eam_asset_event_tenant ON eam_asset_event
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_depreciation_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_depreciation_run FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_depreciation_run_tenant ON eam_depreciation_run;
CREATE POLICY p_eam_depreciation_run_tenant ON eam_depreciation_run
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_depreciation_detail ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_depreciation_detail FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_depreciation_detail_tenant ON eam_depreciation_detail;
CREATE POLICY p_eam_depreciation_detail_tenant ON eam_depreciation_detail
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_inventory_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_inventory_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_inventory_plan_tenant ON eam_inventory_plan;
CREATE POLICY p_eam_inventory_plan_tenant ON eam_inventory_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_inventory_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_inventory_task FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_inventory_task_tenant ON eam_inventory_task;
CREATE POLICY p_eam_inventory_task_tenant ON eam_inventory_task
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
