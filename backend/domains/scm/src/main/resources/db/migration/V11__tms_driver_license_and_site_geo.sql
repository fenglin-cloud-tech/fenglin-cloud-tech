-- TMS 司机准驾资质与网点地理信息（DEF-05 / DEF-06）
--
-- 背景：
-- 1) 司机主数据已有 driver_license_type（准驾车型）与 qualification_valid_to（从业资格有效期），
--    但班次创建时只接受请求体显式传入，前端班次表单没有这两个字段 → 班次行留空，
--    派车 assign 无条件校验「准驾车型未登记」直接 409，任何班次都无法派车。
--    这里补 license_class（准驾车型，A1/A2/B1/B2/C1/...）与 license_valid_to（驾驶证有效期），
--    由既有列回填并在写入时同步，班次缺省从司机档案带出。
-- 2) 网点（scm_warehouse）只有地址没有城市与经纬度，TMS 主数据把 city 返回为 null，
--    前端按网点带出提货地址时城市/坐标为空，建单被「提货地址无法解析坐标」拦住。
--    补 city/lat/lng 并给演示网点填真实坐标。

ALTER TABLE scm_tms_driver ADD COLUMN license_class VARCHAR(16);
ALTER TABLE scm_tms_driver ADD COLUMN license_valid_to DATE;

-- 既有数据回填：准驾车型沿用 driver_license_type，有效期先沿用从业资格有效期
UPDATE scm_tms_driver SET license_class = driver_license_type WHERE license_class IS NULL;
UPDATE scm_tms_driver SET license_valid_to = qualification_valid_to WHERE license_valid_to IS NULL;

UPDATE scm_tms_driver SET license_valid_to = DATE '2029-12-31' WHERE id = 'drv_demo_001';
UPDATE scm_tms_driver SET license_valid_to = DATE '2028-08-31' WHERE id = 'drv_demo_002';
UPDATE scm_tms_driver SET license_valid_to = DATE '2030-03-31' WHERE id = 'drv_demo_003';

ALTER TABLE scm_warehouse ADD COLUMN city VARCHAR(32);
ALTER TABLE scm_warehouse ADD COLUMN lat DECIMAL(10,6);
ALTER TABLE scm_warehouse ADD COLUMN lng DECIMAL(10,6);

UPDATE scm_warehouse SET city = '上海', lat = 31.230400, lng = 121.473700
 WHERE id IN ('wh_demo_001', 'site_sh_01');
UPDATE scm_warehouse SET city = '苏州', lat = 31.298900, lng = 120.585300
 WHERE id IN ('wh_demo_002', 'site_sz_01', 'wh_second_001', 'site_mfg_01');
UPDATE scm_warehouse SET city = '南京', lat = 32.060300, lng = 118.796900
 WHERE id = 'site_nj_01';
