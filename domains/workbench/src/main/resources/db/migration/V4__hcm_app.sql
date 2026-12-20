-- 组织人事应用上线：将「丰麟云人力」占位改为「组织人事」并开放工作台统一入口 /apps/hcm。
-- 其他应用保持不变。

UPDATE wb_app
SET name = '组织人事',
    description = '组织架构、员工花名册、入转调离与劳动合同',
    availability = 'READY',
    entry_path = '/apps/hcm'
WHERE app_id = 'fl-hcm';
