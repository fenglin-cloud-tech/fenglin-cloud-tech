-- B1：网关路由/规则可管理化。
-- 设计口径：
--   1) hub_gw_route 增加草稿/发布双态：编辑只写草稿字段，发布时把当前字段快照进 published_config，
--      旧发布快照进入 previous_config，供回滚使用；published_version 每次发布/回滚自增；
--   2) hub_gw_gray_rule 承载两类规则：GRAY 按 route_id + match_header/match_value 命中后改写 target_uri，
--      RATE_LIMIT 按 match_path 前缀 + method 限制 qps（1 秒窗口）；
--   3) 两张表沿用平台级配置语义（tenant_id 默认 0），不新增 RLS。
SET search_path TO fenglin_hub, public;

-- ---------------------------------------------------------------------------
-- 1. 路由发布状态
-- ---------------------------------------------------------------------------
ALTER TABLE hub_gw_route
    ADD COLUMN IF NOT EXISTS status varchar(16) NOT NULL DEFAULT 'DRAFT';
ALTER TABLE hub_gw_route
    ADD COLUMN IF NOT EXISTS published_config jsonb;
ALTER TABLE hub_gw_route
    ADD COLUMN IF NOT EXISTS previous_config jsonb;
ALTER TABLE hub_gw_route
    ADD COLUMN IF NOT EXISTS published_at timestamptz;
ALTER TABLE hub_gw_route
    ADD COLUMN IF NOT EXISTS published_by bigint;
ALTER TABLE hub_gw_route
    ADD COLUMN IF NOT EXISTS published_version integer NOT NULL DEFAULT 0;

ALTER TABLE hub_gw_route
    DROP CONSTRAINT IF EXISTS ck_hub_gw_route_status;
ALTER TABLE hub_gw_route
    ADD CONSTRAINT ck_hub_gw_route_status CHECK (status IN ('DRAFT', 'PUBLISHED'));

CREATE INDEX IF NOT EXISTS idx_hub_gw_route_status
    ON hub_gw_route (status, enabled, sort_order);

COMMENT ON COLUMN hub_gw_route.status IS '发布状态：DRAFT 草稿 / PUBLISHED 已发布（仅已发布路由进入网关快照）';
COMMENT ON COLUMN hub_gw_route.published_config IS '当前生效配置快照（route_id/uri/predicates/filters/sort_order/enabled）';
COMMENT ON COLUMN hub_gw_route.previous_config IS '上一版已发布配置快照，用于回滚；从未发布过为 NULL';
COMMENT ON COLUMN hub_gw_route.published_version IS '发布版本号，每次发布/回滚自增';

-- ---------------------------------------------------------------------------
-- 2. 灰度 / 限流规则
-- ---------------------------------------------------------------------------
-- 限流规则不绑定具体路由，route_id 允许为空
ALTER TABLE hub_gw_gray_rule ALTER COLUMN route_id DROP NOT NULL;

ALTER TABLE hub_gw_gray_rule
    ADD COLUMN IF NOT EXISTS rule_type varchar(16) NOT NULL DEFAULT 'GRAY';
ALTER TABLE hub_gw_gray_rule
    ADD COLUMN IF NOT EXISTS target_uri varchar(512);
ALTER TABLE hub_gw_gray_rule
    ADD COLUMN IF NOT EXISTS match_path varchar(512);
ALTER TABLE hub_gw_gray_rule
    ADD COLUMN IF NOT EXISTS qps integer;
ALTER TABLE hub_gw_gray_rule
    ADD COLUMN IF NOT EXISTS method varchar(16);

ALTER TABLE hub_gw_gray_rule
    DROP CONSTRAINT IF EXISTS ck_hub_gw_gray_rule_type;
ALTER TABLE hub_gw_gray_rule
    ADD CONSTRAINT ck_hub_gw_gray_rule_type CHECK (rule_type IN ('GRAY', 'RATE_LIMIT'));

COMMENT ON COLUMN hub_gw_gray_rule.rule_type IS '规则类型：GRAY 灰度分流 / RATE_LIMIT 路径限流';
COMMENT ON COLUMN hub_gw_gray_rule.target_uri IS '灰度命中的目标地址，如 http://localhost:19002（保留原 path 与 query）';
COMMENT ON COLUMN hub_gw_gray_rule.match_path IS '限流路径前缀，如 /api/collab/v1/docs/';
COMMENT ON COLUMN hub_gw_gray_rule.qps IS '每秒允许请求数（1 秒固定窗口）';
COMMENT ON COLUMN hub_gw_gray_rule.method IS '限流限定方法，空表示不限方法';
