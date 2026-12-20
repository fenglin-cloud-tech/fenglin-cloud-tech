-- P3 性能：花名册关键字检索与列表排序索引
--
-- 背景（压测证据）：GET /api/hcm/employees 的关键字过滤为
--   LOWER(name) LIKE '%kw%' OR LOWER(employee_no) LIKE ? OR LOWER(COALESCE(mobile,'')) LIKE ?
--   OR LOWER(COALESCE(email,'')) LIKE ?
-- 四个分支均为前后通配，B-Tree 无法命中，10,000 员工规模下退化为全表顺序扫描；
-- 分页排序 ORDER BY hire_date DESC, employee_no 亦无索引，需要额外 Sort。
--
-- 说明：trigram（pg_trgm）索引需要数据库 owner 具备 CREATE EXTENSION 权限；
-- 托管型 PostgreSQL 若由平台统一安装扩展，可移除下面的 CREATE EXTENSION 行。
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_hcm_employee_trgm_name
    ON hcm_employee USING gin (lower(name) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS idx_hcm_employee_trgm_no
    ON hcm_employee USING gin (lower(employee_no) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS idx_hcm_employee_trgm_mobile
    ON hcm_employee USING gin (lower(COALESCE(mobile, '')) gin_trgm_ops);
CREATE INDEX IF NOT EXISTS idx_hcm_employee_trgm_email
    ON hcm_employee USING gin (lower(COALESCE(email, '')) gin_trgm_ops);

-- 列表默认排序（hire_date DESC, employee_no）与状态过滤
CREATE INDEX IF NOT EXISTS idx_hcm_employee_tenant_hire
    ON hcm_employee (tenant_id, hire_date DESC, employee_no);
CREATE INDEX IF NOT EXISTS idx_hcm_employee_tenant_status
    ON hcm_employee (tenant_id, status);
