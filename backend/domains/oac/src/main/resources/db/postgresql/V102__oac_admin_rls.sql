-- PostgreSQL 行级安全：协同办公行政服务（FL-OAC-03）全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE oac_admin_vehicle ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_vehicle FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_vehicle_tenant ON oac_admin_vehicle;
CREATE POLICY p_oac_admin_vehicle_tenant ON oac_admin_vehicle
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_driver ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_driver FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_driver_tenant ON oac_admin_driver;
CREATE POLICY p_oac_admin_driver_tenant ON oac_admin_driver
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_vehicle_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_vehicle_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_vehicle_request_tenant ON oac_admin_vehicle_request;
CREATE POLICY p_oac_admin_vehicle_request_tenant ON oac_admin_vehicle_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_visitor ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_visitor FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_visitor_tenant ON oac_admin_visitor;
CREATE POLICY p_oac_admin_visitor_tenant ON oac_admin_visitor
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_access_pass ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_access_pass FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_access_pass_tenant ON oac_admin_access_pass;
CREATE POLICY p_oac_admin_access_pass_tenant ON oac_admin_access_pass
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_supply_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_supply_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_supply_item_tenant ON oac_admin_supply_item;
CREATE POLICY p_oac_admin_supply_item_tenant ON oac_admin_supply_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_supply_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_supply_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_supply_request_tenant ON oac_admin_supply_request;
CREATE POLICY p_oac_admin_supply_request_tenant ON oac_admin_supply_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_supply_request_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_supply_request_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_supply_request_line_tenant
    ON oac_admin_supply_request_line;
CREATE POLICY p_oac_admin_supply_request_line_tenant ON oac_admin_supply_request_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_supply_issue ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_supply_issue FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_supply_issue_tenant ON oac_admin_supply_issue;
CREATE POLICY p_oac_admin_supply_issue_tenant ON oac_admin_supply_issue
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_meal_menu ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_meal_menu FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_meal_menu_tenant ON oac_admin_meal_menu;
CREATE POLICY p_oac_admin_meal_menu_tenant ON oac_admin_meal_menu
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_meal_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_meal_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_meal_order_tenant ON oac_admin_meal_order;
CREATE POLICY p_oac_admin_meal_order_tenant ON oac_admin_meal_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_meal_subsidy ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_meal_subsidy FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_meal_subsidy_tenant ON oac_admin_meal_subsidy;
CREATE POLICY p_oac_admin_meal_subsidy_tenant ON oac_admin_meal_subsidy
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_dorm_room ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_dorm_room FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_dorm_room_tenant ON oac_admin_dorm_room;
CREATE POLICY p_oac_admin_dorm_room_tenant ON oac_admin_dorm_room
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_dorm_assignment ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_dorm_assignment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_dorm_assignment_tenant ON oac_admin_dorm_assignment;
CREATE POLICY p_oac_admin_dorm_assignment_tenant ON oac_admin_dorm_assignment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_expense ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_expense FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_expense_tenant ON oac_admin_expense;
CREATE POLICY p_oac_admin_expense_tenant ON oac_admin_expense
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_expense_claim ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_expense_claim FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_expense_claim_tenant ON oac_admin_expense_claim;
CREATE POLICY p_oac_admin_expense_claim_tenant ON oac_admin_expense_claim
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_service_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_service_catalog FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_service_catalog_tenant ON oac_admin_service_catalog;
CREATE POLICY p_oac_admin_service_catalog_tenant ON oac_admin_service_catalog
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_ticket ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_ticket FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_ticket_tenant ON oac_admin_ticket;
CREATE POLICY p_oac_admin_ticket_tenant ON oac_admin_ticket
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE oac_admin_ticket_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE oac_admin_ticket_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_oac_admin_ticket_log_tenant ON oac_admin_ticket_log;
CREATE POLICY p_oac_admin_ticket_log_tenant ON oac_admin_ticket_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
