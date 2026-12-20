-- 制造域批次一剩余三单元上线：应用中心新增「生产执行」「质量管理」「设备与 TPM」入口，
-- 均归属丰麟云制造微应用，前端按 tab 切换：/apps/mom?tab=execution|quality|equipment。
-- 制造域服务 fl-mom（8098），表前缀 mom_*，权限点 mom:execution:* / mom:quality:* / mom:equipment:*。

INSERT INTO wb_app (tenant_id, app_id, name, brand, domain, description, availability,
                    entry_path, sort_order, created_at)
SELECT t.tenant_id, a.app_id, a.name, '丰麟云制造', 'MOM', a.description, 'READY',
       a.entry_path, a.sort_order, TIMESTAMP '2026-12-18 00:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-mom-execution' AS app_id, '生产执行' AS name,
           '派工到工位/班组、工序报工（良品/不良/工时）、工单与批次条码、在制 WIP、安灯异常与生产看板达成率' AS description,
           '/apps/mom?tab=execution' AS entry_path, 97 AS sort_order
    UNION ALL
    SELECT 'fl-mom-quality', '质量管理',
           'IQC/IPQC/OQC 检验单与抽样方案、检验项判定、NCR 不良处理与 8D 报告、批次/序列号追溯、SPC 控制图',
           '/apps/mom?tab=quality', 98
    UNION ALL
    SELECT 'fl-mom-equipment', '设备与 TPM',
           '设备台账（关联 EAM 主数据）、点检与保养计划任务、维修工单与备件领用、停机记录与 OEE、IoT 采集接入',
           '/apps/mom?tab=equipment', 99
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app x WHERE x.tenant_id = t.tenant_id AND x.app_id = a.app_id);

INSERT INTO wb_app_subscription (tenant_id, app_id, status, mock_flag, subscribed_at,
                                 last_used_at)
SELECT t.tenant_id, a.app_id, 'SUBSCRIBED', FALSE, TIMESTAMP '2026-12-18 00:00:00', NULL
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fl-mom-execution' AS app_id
    UNION ALL
    SELECT 'fl-mom-quality'
    UNION ALL
    SELECT 'fl-mom-equipment'
) a
WHERE NOT EXISTS (SELECT 1 FROM wb_app_subscription s
                  WHERE s.tenant_id = t.tenant_id AND s.app_id = a.app_id);
