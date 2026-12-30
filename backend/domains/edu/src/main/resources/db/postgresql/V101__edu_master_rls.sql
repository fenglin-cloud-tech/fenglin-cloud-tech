-- 教育主数据（V6）租户隔离：校区、学期、年级逐表启用并强制 RLS。
-- 与 V100 口径一致；新增迁移避免改写已应用脚本的 Flyway 校验和。

ALTER TABLE edu_campus ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_campus FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_campus_tenant ON edu_campus;
CREATE POLICY p_edu_campus_tenant ON edu_campus
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_semester ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_semester FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_semester_tenant ON edu_semester;
CREATE POLICY p_edu_semester_tenant ON edu_semester
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE edu_grade ENABLE ROW LEVEL SECURITY;
ALTER TABLE edu_grade FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_edu_grade_tenant ON edu_grade;
CREATE POLICY p_edu_grade_tenant ON edu_grade
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
