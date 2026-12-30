-- 财务会计应用上线：将「丰麟云财务」占位改为「财务会计」并开放工作台统一入口 /apps/fin。
-- 其他应用保持不变。

UPDATE wb_app
SET name = '财务会计',
    description = '总账、凭证、期末结账与财务报表',
    availability = 'READY',
    entry_path = '/apps/fin'
WHERE app_id = 'fl-fin';
