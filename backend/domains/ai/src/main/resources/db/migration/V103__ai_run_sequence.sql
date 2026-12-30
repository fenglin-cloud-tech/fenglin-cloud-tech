-- 智能应用域：预测批次号取号序列（按租户 + 月份前缀）。
-- 目的：用行级锁的序列表取代 COUNT(*)+1，避免并发下取到相同批次号。
-- 取号语句：先 INSERT ... ON CONFLICT DO NOTHING 保证行存在，
-- 再 SELECT ... FOR UPDATE + UPDATE 原子递增（仅锁定本租户本前缀的一行，不锁全表）。

CREATE TABLE ai_run_sequence (
    tenant_id   VARCHAR(32) NOT NULL,
    prefix      VARCHAR(16) NOT NULL,
    next_value  BIGINT      NOT NULL,
    updated_at  TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, prefix)
);
