-- PostgreSQL 行级安全：供应链全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE scm_supplier_category ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_supplier_category FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_supplier_category_tenant ON scm_supplier_category;
CREATE POLICY p_scm_supplier_category_tenant ON scm_supplier_category
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_supplier ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_supplier FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_supplier_tenant ON scm_supplier;
CREATE POLICY p_scm_supplier_tenant ON scm_supplier
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_supplier_qualification ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_supplier_qualification FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_supplier_qualification_tenant ON scm_supplier_qualification;
CREATE POLICY p_scm_supplier_qualification_tenant ON scm_supplier_qualification
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_supplier_evaluation ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_supplier_evaluation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_supplier_evaluation_tenant ON scm_supplier_evaluation;
CREATE POLICY p_scm_supplier_evaluation_tenant ON scm_supplier_evaluation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_purchase_requisition ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_purchase_requisition FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_purchase_requisition_tenant ON scm_purchase_requisition;
CREATE POLICY p_scm_purchase_requisition_tenant ON scm_purchase_requisition
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_purchase_requisition_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_purchase_requisition_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_purchase_requisition_line_tenant ON scm_purchase_requisition_line;
CREATE POLICY p_scm_purchase_requisition_line_tenant ON scm_purchase_requisition_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_purchase_rfq ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_purchase_rfq FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_purchase_rfq_tenant ON scm_purchase_rfq;
CREATE POLICY p_scm_purchase_rfq_tenant ON scm_purchase_rfq
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_purchase_quote ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_purchase_quote FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_purchase_quote_tenant ON scm_purchase_quote;
CREATE POLICY p_scm_purchase_quote_tenant ON scm_purchase_quote
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_purchase_quote_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_purchase_quote_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_purchase_quote_line_tenant ON scm_purchase_quote_line;
CREATE POLICY p_scm_purchase_quote_line_tenant ON scm_purchase_quote_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_purchase_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_purchase_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_purchase_order_tenant ON scm_purchase_order;
CREATE POLICY p_scm_purchase_order_tenant ON scm_purchase_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_purchase_order_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_purchase_order_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_purchase_order_line_tenant ON scm_purchase_order_line;
CREATE POLICY p_scm_purchase_order_line_tenant ON scm_purchase_order_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_goods_receipt ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_goods_receipt FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_goods_receipt_tenant ON scm_goods_receipt;
CREATE POLICY p_scm_goods_receipt_tenant ON scm_goods_receipt
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_goods_receipt_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_goods_receipt_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_goods_receipt_line_tenant ON scm_goods_receipt_line;
CREATE POLICY p_scm_goods_receipt_line_tenant ON scm_goods_receipt_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_price_library ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_price_library FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_price_library_tenant ON scm_price_library;
CREATE POLICY p_scm_price_library_tenant ON scm_price_library
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_warehouse ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_warehouse FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_warehouse_tenant ON scm_warehouse;
CREATE POLICY p_scm_warehouse_tenant ON scm_warehouse
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_location ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_location FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_location_tenant ON scm_location;
CREATE POLICY p_scm_location_tenant ON scm_location
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_material ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_material FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_material_tenant ON scm_material;
CREATE POLICY p_scm_material_tenant ON scm_material
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_stock ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_stock FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_stock_tenant ON scm_stock;
CREATE POLICY p_scm_stock_tenant ON scm_stock
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_stock_movement ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_stock_movement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_stock_movement_tenant ON scm_stock_movement;
CREATE POLICY p_scm_stock_movement_tenant ON scm_stock_movement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_stock_reservation ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_stock_reservation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_stock_reservation_tenant ON scm_stock_reservation;
CREATE POLICY p_scm_stock_reservation_tenant ON scm_stock_reservation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_stocktake ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_stocktake FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_stocktake_tenant ON scm_stocktake;
CREATE POLICY p_scm_stocktake_tenant ON scm_stocktake
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_stocktake_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_stocktake_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_stocktake_line_tenant ON scm_stocktake_line;
CREATE POLICY p_scm_stocktake_line_tenant ON scm_stocktake_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_stock_alert ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_stock_alert FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_stock_alert_tenant ON scm_stock_alert;
CREATE POLICY p_scm_stock_alert_tenant ON scm_stock_alert
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
