-- 投递与死信的查询/重试索引、保留策略辅助（迁移 I-05）。
-- 说明：设计要求的 webhook_delivery 按月物理分区依赖 PostgreSQL 原生分区表重建，
-- 本迁移先落索引与归档视图，分区改造在容量压测确认单表规模后单独执行（不改语义）。
-- 回滚：DROP INDEX / DROP VIEW。

CREATE INDEX IF NOT EXISTS idx_wd_due ON webhook_delivery (status, next_attempt_at);
CREATE INDEX IF NOT EXISTS idx_wd_event ON webhook_delivery (event_id);
CREATE INDEX IF NOT EXISTS idx_wd_tenant_created ON webhook_delivery (tenant_id, created_at);

CREATE INDEX IF NOT EXISTS idx_dl_source_status ON dead_letter (source, status, created_at);
CREATE INDEX IF NOT EXISTS idx_dl_expire ON dead_letter (expire_at);

CREATE INDEX IF NOT EXISTS idx_sr_status_time ON sync_run (status, started_at);
CREATE INDEX IF NOT EXISTS idx_sj_tenant_status ON sync_job (tenant_id, status);

-- 归档候选视图：由运维 Job 按保留期（投递 30 天、死信 90 天）取数后清理。
-- 时间条件放在运维 Job 中（避免 H2/PostgreSQL 的 INTERVAL 语法差异）。
CREATE VIEW v_webhook_delivery_archive_candidate AS
SELECT delivery_id, tenant_id, subscription_id, status, created_at
  FROM webhook_delivery
 WHERE status IN ('SUCCEEDED', 'DEAD', 'DROPPED');

CREATE VIEW v_dead_letter_archive_candidate AS
SELECT dead_letter_id, tenant_id, source, status, created_at, expire_at
  FROM dead_letter
 WHERE status IN ('REPLAYED', 'DISCARDED');
