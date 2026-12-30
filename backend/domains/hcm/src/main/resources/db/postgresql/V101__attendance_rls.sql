-- PostgreSQL 行级安全：考勤与排班全部业务表按租户隔离（与业务层 tenant_id 条件双保险）。

ALTER TABLE att_shift ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_shift FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_shift_tenant ON att_shift;
CREATE POLICY p_att_shift_tenant ON att_shift
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_schedule_template ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_schedule_template FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_schedule_template_tenant ON att_schedule_template;
CREATE POLICY p_att_schedule_template_tenant ON att_schedule_template
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_schedule ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_schedule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_schedule_tenant ON att_schedule;
CREATE POLICY p_att_schedule_tenant ON att_schedule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_clock_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_clock_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_clock_record_tenant ON att_clock_record;
CREATE POLICY p_att_clock_record_tenant ON att_clock_record
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_leave_type ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_leave_type FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_leave_type_tenant ON att_leave_type;
CREATE POLICY p_att_leave_type_tenant ON att_leave_type
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_leave_balance ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_leave_balance FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_leave_balance_tenant ON att_leave_balance;
CREATE POLICY p_att_leave_balance_tenant ON att_leave_balance
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_leave_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_leave_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_leave_request_tenant ON att_leave_request;
CREATE POLICY p_att_leave_request_tenant ON att_leave_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_overtime_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_overtime_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_overtime_request_tenant ON att_overtime_request;
CREATE POLICY p_att_overtime_request_tenant ON att_overtime_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_exception ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_exception FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_exception_tenant ON att_exception;
CREATE POLICY p_att_exception_tenant ON att_exception
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_month_summary ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_month_summary FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_month_summary_tenant ON att_month_summary;
CREATE POLICY p_att_month_summary_tenant ON att_month_summary
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE att_month_close ENABLE ROW LEVEL SECURITY;
ALTER TABLE att_month_close FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_att_month_close_tenant ON att_month_close;
CREATE POLICY p_att_month_close_tenant ON att_month_close
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
