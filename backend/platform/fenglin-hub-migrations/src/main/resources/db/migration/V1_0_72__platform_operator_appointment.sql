-- OPEN-06 二期 P2-2：平台超管任命/审批/撤销/续期与账号保护。
-- 全局表：任命单与审批记录不带 tenant_id、不启用租户 RLS；平台运维身份仍以
-- hub_platform_operator 为唯一来源，任免只改变白名单与生命周期字段。
-- 存量白名单回填 effective_at=created_at、appointment_id=NULL，标记为 LEGACY_BOOTSTRAP；
-- 不强制补任命单，由平台侧在 30 天内补录或设置 expire_at。
-- 回滚（顺序不能反，先停 IAM 保护检查）：
--   DROP TABLE hub_platform_appointment_approval;
--   DROP TABLE hub_platform_appointment;
--   ALTER TABLE hub_user DROP COLUMN platform_protected_at, DROP COLUMN platform_protected;
--   ALTER TABLE hub_platform_operator DROP COLUMN revoke_reason, DROP COLUMN revoked_by,
--     DROP COLUMN revoked_at, DROP COLUMN appointment_id, DROP COLUMN effective_at;
--   DELETE FROM hub_permission WHERE code LIKE 'platform:operator:%';

SET search_path TO fenglin_hub, public;

-- 1. hub_platform_operator：预约生效、任期、撤销与任命单关联。
ALTER TABLE hub_platform_operator
    ADD COLUMN effective_at  timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN appointment_id bigint,
    ADD COLUMN revoked_at     timestamptz,
    ADD COLUMN revoked_by     bigint,
    ADD COLUMN revoke_reason  varchar(512);

UPDATE hub_platform_operator SET effective_at = created_at WHERE effective_at > created_at;

CREATE INDEX idx_hub_platform_operator_active
    ON hub_platform_operator (status, effective_at, expire_at) WHERE deleted = 0;

COMMENT ON COLUMN hub_platform_operator.effective_at IS '预约生效时间；配合 expire_at 由查询 lazy 生效/失效';
COMMENT ON COLUMN hub_platform_operator.appointment_id IS '最近一次生效的任命单；DBA 初始种子为空（LEGACY_BOOTSTRAP）';

-- 2. 任命单：APPOINT/RENEW/REVOKE/MFA_RESET 共用一张单，审批链固定为 OPERATOR + SECURITY。
CREATE TABLE hub_platform_appointment (
    id              bigint       NOT NULL,
    action          varchar(16)  NOT NULL,
    subject_user_id bigint       NOT NULL,
    home_tenant_id  bigint       NOT NULL,
    status          varchar(16)  NOT NULL DEFAULT 'PENDING',
    reason          varchar(512) NOT NULL,
    requested_by    bigint       NOT NULL,
    requested_at    timestamptz  NOT NULL DEFAULT now(),
    effective_at    timestamptz  NOT NULL,
    expire_at       timestamptz,
    approval_policy varchar(16)  NOT NULL DEFAULT 'DUAL',
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    deleted         smallint     NOT NULL DEFAULT 0,
    version         integer      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_platform_appointment PRIMARY KEY (id),
    CONSTRAINT ck_hub_platform_appointment_action
        CHECK (action IN ('APPOINT', 'REVOKE', 'RENEW', 'MFA_RESET')),
    CONSTRAINT ck_hub_platform_appointment_status
        CHECK (status IN ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED', 'EFFECTIVE', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_hub_platform_appointment_policy
        CHECK (approval_policy IN ('SINGLE', 'DUAL')),
    CONSTRAINT ck_hub_platform_appointment_expire
        CHECK (expire_at IS NULL OR expire_at > effective_at),
    CONSTRAINT ck_hub_platform_appointment_expire_required
        CHECK (action NOT IN ('APPOINT', 'RENEW') OR expire_at IS NOT NULL)
);

CREATE UNIQUE INDEX uk_hub_platform_appointment_pending
    ON hub_platform_appointment (subject_user_id)
    WHERE status IN ('DRAFT', 'PENDING', 'APPROVED') AND deleted = 0;
CREATE INDEX idx_hub_platform_appointment_status
    ON hub_platform_appointment (status, effective_at);
CREATE INDEX idx_hub_platform_appointment_requester
    ON hub_platform_appointment (requested_by, requested_at DESC);

CREATE TRIGGER trg_hub_platform_appointment_updated_at
    BEFORE UPDATE ON hub_platform_appointment
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE ON hub_platform_appointment TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_platform_appointment IS '平台运维任命单（OPEN-06 二期 P2-2）：全局表，不启用租户 RLS';

-- 3. 审批记录：每一步一条，不允许同一人同一事务跨步审批。
CREATE TABLE hub_platform_appointment_approval (
    id             bigint      NOT NULL,
    appointment_id bigint      NOT NULL,
    step_no        integer     NOT NULL,
    approver_id    bigint      NOT NULL,
    approver_role  varchar(32) NOT NULL,
    decision       varchar(16) NOT NULL,
    comment        varchar(512),
    decided_at     timestamptz NOT NULL DEFAULT now(),
    created_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_hub_platform_appointment_approval PRIMARY KEY (id),
    CONSTRAINT ck_hub_platform_appointment_approval_role
        CHECK (approver_role IN ('OPERATOR', 'SECURITY')),
    CONSTRAINT ck_hub_platform_appointment_approval_decision
        CHECK (decision IN ('APPROVE', 'REJECT'))
);

CREATE UNIQUE INDEX uk_hub_platform_appointment_approval
    ON hub_platform_appointment_approval (appointment_id, step_no, approver_id);
CREATE INDEX idx_hub_platform_appointment_approval
    ON hub_platform_appointment_approval (appointment_id, step_no);

GRANT SELECT, INSERT ON hub_platform_appointment_approval TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_platform_appointment_approval IS '平台运维任命审批记录（OPEN-06 二期 P2-2）：全局表';

-- 4. hub_user：平台受保护账号标记；沿用既有租户 RLS，不新增策略。
ALTER TABLE hub_user
    ADD COLUMN platform_protected    smallint NOT NULL DEFAULT 0,
    ADD COLUMN platform_protected_at timestamptz;

CREATE INDEX idx_hub_user_platform_protected
    ON hub_user (tenant_id) WHERE platform_protected = 1;

COMMENT ON COLUMN hub_user.platform_protected IS '平台受保护账号：IAM 停用/改密/重置 MFA/角色分配一律 409 + HIGH 审计';

-- 5. 权限码：平台运维权限由认证服务在解析启用中平台运维时动态追加；
--    approve:security 只通过角色授予，保证安全审批人与普通运维分离。
INSERT INTO hub_permission (id, code, name, type, domain, sort, deleted)
SELECT base.max_id + v.rn, v.code, v.name, 'API', 'platform', v.sort, 0
  FROM (SELECT COALESCE(max(id), 0) AS max_id FROM hub_permission) base
 CROSS JOIN (VALUES
        (1, 'platform:operator:appoint:request', '平台运维任命提名', 101),
        (2, 'platform:operator:appoint:approve', '平台运维任命审批', 102),
        (3, 'platform:operator:appoint:approve:security', '平台运维任命安全审批', 103),
        (4, 'platform:operator:revoke', '平台运维罢免', 104),
        (5, 'platform:operator:read', '平台运维名单查看', 105),
        (6, 'platform:operator:mfa:reset', '平台运维 MFA 重置', 106)
     ) AS v(rn, code, name, sort)
ON CONFLICT (code) DO NOTHING;
