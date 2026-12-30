-- P4 第二轮性能补强 · BI 驾驶舱刷新（50 并发 P95 目标 ≤ 900ms）
--
-- 证据（docs/perf/09 第 2 节）：50 并发刷新驾驶舱时，
--   * 45/50 个 Tomcat 线程阻塞在刷新信号量上（信号量默认 4）；
--   * 其余线程的热点在 `bi_dataset_row` 的行数 × 组件数的全表扫描，
--     且每行都要把 `row_json`（text）强转成 jsonb 再取键（pg_stat_statements 里
--     单条聚合语句 mean ≈ 20~40ms，一次刷新要跑 2 × 组件数 条）。
--
-- 本迁移只做「存储形态」优化，不改变任何业务字段与查询口径：
--   1) 生成列 row_jsonb：把 text→jsonb 的解析结果固化到列上（写入时解析一次，
--      读取时直接取，避免每次聚合都逐行解析 JSON）；
--   2) (tenant_id, dataset_id, row_no) 索引：让「同一租户 + 同一数据集 + 前 N 行」
--      的聚合范围走索引扫描，而不是整表扫描；
--   3) 常用维度字段的表达式索引：让按维度分组的刷新在维度选择性高时可直接走索引。
--
-- 兼容性：全部 IF NOT EXISTS，可在已有数据的库上在线添加（12,000 行 ≈ 亚秒级）；
-- 如其它分支已添加同名对象则自动跳过，不会冲突。

ALTER TABLE bi_dataset_row
    ADD COLUMN IF NOT EXISTS row_jsonb jsonb
        GENERATED ALWAYS AS (row_json::jsonb) STORED;

CREATE INDEX IF NOT EXISTS idx_bi_row_tenant_dataset_no
    ON bi_dataset_row (tenant_id, dataset_id, row_no);

CREATE INDEX IF NOT EXISTS idx_bi_row_tenant_dataset_region
    ON bi_dataset_row (tenant_id, dataset_id, ((row_jsonb ->> 'region')));

CREATE INDEX IF NOT EXISTS idx_bi_row_tenant_dataset_channel
    ON bi_dataset_row (tenant_id, dataset_id, ((row_jsonb ->> 'channel')));

CREATE INDEX IF NOT EXISTS idx_bi_row_tenant_dataset_category
    ON bi_dataset_row (tenant_id, dataset_id, ((row_jsonb ->> 'category')));
