-- 薪酬与个税业务接入科目：社会保险费、住房公积金、代扣个人所得税。
-- 独立挂在一级科目下且无期初余额，避免影响既有资产负债表的末级科目口径。

INSERT INTO fin_account (id, tenant_id, code, name, parent_id, level_no, account_type,
                         balance_direction, auxiliary_dims, status, sort_order,
                         created_at, updated_at)
SELECT t.tenant_id || '_a_' || a.code, t.tenant_id, a.code, a.name, NULL, 1, 'LIABILITY',
       'CREDIT', NULL, 'ACTIVE', a.sort_order, TIMESTAMP '2026-12-01 00:00:00',
       TIMESTAMP '2026-12-01 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT '2212' AS code, '应付社会保险费' AS name, 105 AS sort_order
    UNION ALL SELECT '2213', '应付住房公积金', 106
    UNION ALL SELECT '2222', '应交个人所得税', 112
) a;
