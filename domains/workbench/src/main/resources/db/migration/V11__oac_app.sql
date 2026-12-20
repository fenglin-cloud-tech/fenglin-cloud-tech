-- 协同办公上线：工作台应用中心「协同」占位升级为「协同办公」，入口指向 /apps/oac。
-- 保留原 app_id（fl-oa）以兼容历史待办与动态中的应用标识，仅更新名称、可用性与入口。

UPDATE wb_app
SET name         = '协同办公',
    brand        = '丰麟云协同',
    description  = '公告、文档与知识库、会议、日程与任务协同',
    availability = 'READY',
    entry_path   = '/apps/oac'
WHERE app_id = 'fl-oa';
