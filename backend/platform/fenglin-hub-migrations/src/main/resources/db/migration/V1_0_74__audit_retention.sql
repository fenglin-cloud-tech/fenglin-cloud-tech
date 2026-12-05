-- OPEN-06 二期 2.4：审计日志保留策略、legal hold、归档与月分区退役。
-- 设计口径：
--   1) 归档统一保留 5 年；在线期按事件类别区分 STANDARD/SECURITY/PLATFORM；
--   2) 月分区取整月最高事件类别，整月只有在所有租户都满足且无 legal hold 时才退役；
--   3) 归档元数据（URI/校验和）首期仅平台运维可见，租户侧只暴露“已归档”最小信息；
--   4) 退役状态机 CANDIDATE→ARCHIVING→ARCHIVED→RETIRED→PURGED，7 天后悔窗口内可 RESTORED；
--   5) 归档对象写入“先写后读回校验”，校验失败或链校验失败一律不 DETACH。
-- 权限说明：四张表均为全局表，不带 tenant_id 的业务隔离，不启用 RLS；只有带
--   platform:audit:* 权限且通过 hub_platform_operator 校验的平台运维可访问。
-- 回滚顺序（不能反，先停退役任务与归档接口）：
--   DROP TABLE hub_audit_partition_retirement;
--   DROP TABLE hub_audit_archive;
--   DROP TABLE hub_audit_legal_hold;
--   DROP TABLE hub_audit_retention_policy;
--   DELETE FROM hub_permission WHERE code LIKE 'platform:audit:retention:%'
--      OR code IN ('platform:audit:legal-hold:manage', 'platform:audit:archive:read',
--                  'platform:audit:archive:run', 'platform:audit:archive:restore');
--   ALTER TABLE hub_audit_chain OWNER TO fenglin;

SET search_path TO fenglin_hub, public;

-- ---------------------------------------------------------------------------
-- 0. 链表属主迁移到 fl_ddl_owner
--    PURGED 需要在同一 DDL 事务内“删该月链行 + DROP 已退役分区”，否则会出现
--    “链已删、分区还在”的半完成状态。链表未开 FORCE RLS，属主访问不受 RLS 限制。
--    应用侧 fl_app 的 SELECT/INSERT/UPDATE 授权不受属主变更影响。
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'fl_ddl_owner') THEN
        ALTER TABLE hub_audit_chain OWNER TO fl_ddl_owner;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 保留策略：GLOBAL 为默认值，TENANT 只能延长在线期/归档年限，不能缩短。
-- ---------------------------------------------------------------------------
CREATE TABLE hub_audit_retention_policy (
    id            bigint       NOT NULL,
    scope         varchar(8)   NOT NULL,
    tenant_id     bigint,
    event_class   varchar(16)  NOT NULL,
    online_months integer      NOT NULL,
    archive_years integer      NOT NULL,
    enabled       smallint     NOT NULL DEFAULT 1,
    remark        varchar(512),
    created_by    bigint,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    deleted       smallint     NOT NULL DEFAULT 0,
    version       integer      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_audit_retention_policy PRIMARY KEY (id),
    CONSTRAINT ck_hub_audit_retention_policy_scope
        CHECK (scope IN ('GLOBAL', 'TENANT')),
    CONSTRAINT ck_hub_audit_retention_policy_tenant
        CHECK ((scope = 'GLOBAL' AND tenant_id IS NULL)
            OR (scope = 'TENANT' AND tenant_id > 0)),
    CONSTRAINT ck_hub_audit_retention_policy_class
        CHECK (event_class IN ('STANDARD', 'SECURITY', 'PLATFORM')),
    CONSTRAINT ck_hub_audit_retention_policy_online
        CHECK (online_months BETWEEN 1 AND 120),
    CONSTRAINT ck_hub_audit_retention_policy_archive
        CHECK (archive_years BETWEEN 1 AND 50),
    CONSTRAINT ck_hub_audit_retention_policy_enabled
        CHECK (enabled IN (0, 1))
);

CREATE UNIQUE INDEX uk_hub_audit_retention_policy
    ON hub_audit_retention_policy (scope, coalesce(tenant_id, 0), event_class)
    WHERE deleted = 0;

CREATE TRIGGER trg_hub_audit_retention_policy_updated_at
    BEFORE UPDATE ON hub_audit_retention_policy
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE ON hub_audit_retention_policy TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_audit_retention_policy IS '审计保留策略：全局默认 + 租户只可延长';
COMMENT ON COLUMN hub_audit_retention_policy.online_months IS '在线保留月数；月分区按整月最高事件类别取所有适用策略的最大值';
COMMENT ON COLUMN hub_audit_retention_policy.archive_years IS '归档保留年限；本期统一 5 年';

-- 全局默认：普通 12 个月、安全与平台 24 个月；均归档 5 年。
INSERT INTO hub_audit_retention_policy
    (id, scope, tenant_id, event_class, online_months, archive_years, enabled, remark)
VALUES
    (1, 'GLOBAL', NULL, 'STANDARD', 12, 5, 1, '普通业务审计默认保留 12 个月'),
    (2, 'GLOBAL', NULL, 'SECURITY', 24, 5, 1, '安全类审计保留 24 个月'),
    (3, 'GLOBAL', NULL, 'PLATFORM', 24, 5, 1, '平台级审计保留 24 个月')
ON CONFLICT DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. legal hold：独立表，tenant_id = -1 表示平台范围；from_month <= to_month。
-- ---------------------------------------------------------------------------
CREATE TABLE hub_audit_legal_hold (
    id             bigint       NOT NULL,
    tenant_id      bigint       NOT NULL,
    case_no        varchar(64)  NOT NULL,
    reason         varchar(512) NOT NULL,
    from_month     char(6)      NOT NULL,
    to_month       char(6)      NOT NULL,
    status         varchar(16)  NOT NULL DEFAULT 'ACTIVE',
    set_by         bigint       NOT NULL,
    set_at         timestamptz  NOT NULL DEFAULT now(),
    released_by    bigint,
    released_at    timestamptz,
    release_reason varchar(512),
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now(),
    deleted        smallint     NOT NULL DEFAULT 0,
    version        integer      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_audit_legal_hold PRIMARY KEY (id),
    CONSTRAINT ck_hub_audit_legal_hold_tenant
        CHECK (tenant_id = -1 OR tenant_id > 0),
    CONSTRAINT ck_hub_audit_legal_hold_month
        CHECK (from_month ~ '^[0-9]{6}$' AND to_month ~ '^[0-9]{6}$' AND from_month <= to_month),
    CONSTRAINT ck_hub_audit_legal_hold_status
        CHECK (status IN ('ACTIVE', 'RELEASED')),
    CONSTRAINT ck_hub_audit_legal_hold_release
        CHECK ((status = 'ACTIVE' AND released_at IS NULL)
            OR (status = 'RELEASED' AND released_at IS NOT NULL))
);

CREATE UNIQUE INDEX uk_hub_audit_legal_hold_case
    ON hub_audit_legal_hold (tenant_id, case_no)
    WHERE deleted = 0;
CREATE INDEX idx_hub_audit_legal_hold_month
    ON hub_audit_legal_hold (from_month, to_month) WHERE deleted = 0 AND status = 'ACTIVE';

CREATE TRIGGER trg_hub_audit_legal_hold_updated_at
    BEFORE UPDATE ON hub_audit_legal_hold
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE ON hub_audit_legal_hold TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_audit_legal_hold IS '审计 legal hold：存在 ACTIVE 且覆盖目标月份的 hold 时禁止退役';

-- ---------------------------------------------------------------------------
-- 3. 归档记录：按 (租户, 月份) 一条，记录对象 URI、校验和与链头。
-- ---------------------------------------------------------------------------
CREATE TABLE hub_audit_archive (
    id                bigint        NOT NULL,
    tenant_id         bigint        NOT NULL,
    partition_key     char(6)       NOT NULL,
    partition_name    varchar(64)   NOT NULL,
    period_from       timestamptz   NOT NULL,
    period_to         timestamptz   NOT NULL,
    max_event_class   varchar(16)   NOT NULL,
    log_count         bigint        NOT NULL,
    chain_count       bigint        NOT NULL,
    chain_verified    smallint      NOT NULL DEFAULT 0,
    first_chain_hash  varchar(128),
    last_chain_hash   varchar(128),
    archive_uri       varchar(1024) NOT NULL,
    manifest_uri      varchar(1024) NOT NULL,
    archive_sha256    varchar(128)  NOT NULL,
    manifest_sha256   varchar(128)  NOT NULL,
    worm_mode         varchar(32)   NOT NULL,
    retain_until      timestamptz   NOT NULL,
    object_version_id varchar(256),
    status            varchar(16)   NOT NULL DEFAULT 'ARCHIVED',
    archived_at       timestamptz   NOT NULL DEFAULT now(),
    archived_by       bigint,
    purged_at         timestamptz,
    failure_reason    varchar(512),
    restored_at       timestamptz,
    created_at        timestamptz   NOT NULL DEFAULT now(),
    updated_at        timestamptz   NOT NULL DEFAULT now(),
    deleted           smallint      NOT NULL DEFAULT 0,
    version           integer       NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_audit_archive PRIMARY KEY (id),
    CONSTRAINT ck_hub_audit_archive_class
        CHECK (max_event_class IN ('STANDARD', 'SECURITY', 'PLATFORM')),
    CONSTRAINT ck_hub_audit_archive_chain_verified
        CHECK (chain_verified IN (0, 1)),
    CONSTRAINT ck_hub_audit_archive_worm
        CHECK (worm_mode IN ('S3_OBJECT_LOCK', 'FILESYSTEM_DEV')),
    CONSTRAINT ck_hub_audit_archive_status
        CHECK (status IN ('ARCHIVED', 'PURGED', 'FAILED'))
);

CREATE UNIQUE INDEX uk_hub_audit_archive
    ON hub_audit_archive (tenant_id, partition_key) WHERE deleted = 0;
CREATE INDEX idx_hub_audit_archive_month
    ON hub_audit_archive (partition_key, status);

CREATE TRIGGER trg_hub_audit_archive_updated_at
    BEFORE UPDATE ON hub_audit_archive
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE ON hub_audit_archive TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_audit_archive IS '审计归档记录：对象存储 URI、SHA-256 与链头；非 WORM 时必须显式标记 FILESYSTEM_DEV';
COMMENT ON COLUMN hub_audit_archive.worm_mode IS 'S3_OBJECT_LOCK=已启用 COMPLIANCE 保留；FILESYSTEM_DEV=本地/冷存储，仅校验和保证，非 WORM';

-- ---------------------------------------------------------------------------
-- 4. 月分区退役状态：每个 yyyyMM 一行，状态表同时承担并发 claim。
-- ---------------------------------------------------------------------------
CREATE TABLE hub_audit_partition_retirement (
    partition_key    char(6)      NOT NULL,
    partition_name   varchar(64)  NOT NULL,
    period_from      timestamptz  NOT NULL,
    period_to        timestamptz  NOT NULL,
    max_event_class  varchar(16),
    status           varchar(16)  NOT NULL DEFAULT 'CANDIDATE',
    archive_count    integer      NOT NULL DEFAULT 0,
    archive_verified smallint     NOT NULL DEFAULT 0,
    retire_after     timestamptz,
    purge_after      timestamptz,
    attempt_count    integer      NOT NULL DEFAULT 0,
    last_error       varchar(512),
    block_reason     varchar(512),
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    deleted          smallint     NOT NULL DEFAULT 0,
    version          integer      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_audit_partition_retirement PRIMARY KEY (partition_key),
    CONSTRAINT ck_hub_audit_partition_retirement_class
        CHECK (max_event_class IS NULL OR max_event_class IN ('STANDARD', 'SECURITY', 'PLATFORM')),
    CONSTRAINT ck_hub_audit_partition_retirement_status
        CHECK (status IN ('CANDIDATE', 'ARCHIVING', 'ARCHIVED', 'RETIRED', 'PURGED',
                          'BLOCKED', 'FAILED', 'RESTORED')),
    CONSTRAINT ck_hub_audit_partition_retirement_archive
        CHECK (archive_verified IN (0, 1))
);

CREATE INDEX idx_hub_audit_partition_retirement_status
    ON hub_audit_partition_retirement (status, retire_after);

CREATE TRIGGER trg_hub_audit_partition_retirement_updated_at
    BEFORE UPDATE ON hub_audit_partition_retirement
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE ON hub_audit_partition_retirement TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_audit_partition_retirement IS '审计月分区退役状态机；RESTORED 仅在 7 天后悔窗口内从 RETIRED 恢复';

-- ---------------------------------------------------------------------------
-- 5. 权限码：平台运维动态下发的 6 条审计保留权限。
-- ---------------------------------------------------------------------------
INSERT INTO hub_permission (id, code, name, type, domain, sort, deleted)
SELECT base.max_id + v.rn, v.code, v.name, 'API', 'audit', v.sort, 0
  FROM (SELECT COALESCE(max(id), 0) AS max_id FROM hub_permission) base
 CROSS JOIN (VALUES
        (1, 'platform:audit:retention:read', '审计保留策略查看', 141),
        (2, 'platform:audit:retention:manage', '审计保留策略管理', 142),
        (3, 'platform:audit:legal-hold:manage', '审计 legal hold 管理', 143),
        (4, 'platform:audit:archive:read', '审计归档查看', 144),
        (5, 'platform:audit:archive:run', '审计归档与退役执行', 145),
        (6, 'platform:audit:archive:restore', '审计归档恢复演练', 146)
     ) AS v(rn, code, name, sort)
ON CONFLICT (code) DO NOTHING;
