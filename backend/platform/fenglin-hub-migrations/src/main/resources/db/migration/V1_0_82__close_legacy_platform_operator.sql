-- OPEN-06 收口：存量平台运维必须有到期时间且处于账号保护状态。
-- 一次性数据修正 + 约束 + 巡检视图；不改变业务代码里的任命/审批规则。

SET search_path TO fenglin_hub, public;

-- 1. 存量活跃运维：补齐到期时间，并收敛到 effective_at + 180 天内。
UPDATE hub_platform_operator
   SET expire_at = LEAST(effective_at + interval '180 days', now() + interval '180 days')
 WHERE deleted = 0
   AND status = 'ACTIVE'
   AND expire_at IS NULL;

UPDATE hub_platform_operator
   SET expire_at = effective_at + interval '180 days'
 WHERE deleted = 0
   AND status = 'ACTIVE'
   AND (expire_at <= effective_at OR expire_at > effective_at + interval '180 days');

-- 2. 活跃运维对应账号置为平台保护，禁止租户管理员路径修改。
UPDATE hub_user u
   SET platform_protected = 1,
       platform_protected_at = COALESCE(u.platform_protected_at, now()),
       updated_at = now()
 WHERE u.deleted = 0
   AND u.id IN (SELECT o.user_id
                  FROM hub_platform_operator o
                 WHERE o.deleted = 0
                   AND o.status = 'ACTIVE');

-- 3. 数据库层兜底：ACTIVE 必须有到期时间且不超过 180 天。
ALTER TABLE hub_platform_operator
    ADD CONSTRAINT ck_hub_platform_operator_active_expire
        CHECK (status <> 'ACTIVE'
            OR (expire_at IS NOT NULL
                AND expire_at > effective_at
                AND expire_at <= effective_at + interval '180 days'));

-- 4. 巡检视图：供定时任务/外部监控直接查询异常行。
CREATE OR REPLACE VIEW v_platform_operator_health AS
SELECT o.id,
       o.user_id,
       o.home_tenant_id,
       o.status,
       o.effective_at,
       o.expire_at,
       COALESCE(u.platform_protected, 0) AS platform_protected,
       u.platform_protected_at,
       (o.expire_at IS NULL OR o.expire_at <= now()) AS expired_or_missing,
       (COALESCE(u.platform_protected, 0) <> 1) AS unprotected
  FROM hub_platform_operator o
  LEFT JOIN hub_user u
    ON u.id = o.user_id
   AND u.tenant_id = o.home_tenant_id
   AND u.deleted = 0
 WHERE o.deleted = 0
   AND o.status = 'ACTIVE';

COMMENT ON VIEW v_platform_operator_health IS
    'OPEN-06 平台运维巡检：expired_or_missing/unprotected 任一为 true 需告警';

GRANT SELECT ON v_platform_operator_health TO fl_app;
GRANT SELECT ON v_platform_operator_health TO fl_platform_role;

-- 回滚：
--   DROP VIEW IF EXISTS v_platform_operator_health;
--   ALTER TABLE hub_platform_operator DROP CONSTRAINT IF EXISTS ck_hub_platform_operator_active_expire;
--   UPDATE hub_user SET platform_protected = 0 WHERE id = 9101;
