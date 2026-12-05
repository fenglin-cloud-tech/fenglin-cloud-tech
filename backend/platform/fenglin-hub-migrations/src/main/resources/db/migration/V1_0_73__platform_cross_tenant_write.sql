-- OPEN-06 二期 2.1：跨租户写（动作目录 + 工单 + 双人审批 + 单次写令牌 + 执行记录）。
-- 全局表：动作目录、写工单、审批记录、执行记录均不带 tenant_id、不启用租户 RLS。
-- 平台运维身份仍以 hub_platform_operator 为唯一来源；write_enabled 只允许受控 SQL 打开，
-- 不提供 API 开关，避免写成“平台账号一登录即拥有写权限”。
-- 首批只启用 iam.user.disable、iam.user.mfa.reset；其余动作以 enabled=0 入目录，便于后续灰度。
-- 回滚顺序（不能反，先停网关写分支与 IAM 执行记录）：
--   DROP TABLE hub_platform_write_execution;
--   DROP TABLE hub_platform_write_grant_approval;
--   DROP TABLE hub_platform_write_grant;
--   DROP TABLE hub_platform_write_action;
--   ALTER TABLE hub_platform_operator DROP COLUMN write_enabled;
--   DELETE FROM hub_permission WHERE code LIKE 'platform:tenant:write:%';

SET search_path TO fenglin_hub, public;

-- 1. 动作目录：路径模板 + 方法 + 风险等级 + 是否可逆 + 补偿动作。
CREATE TABLE hub_platform_write_action (
    action_code     varchar(64)  NOT NULL,
    domain          varchar(32)  NOT NULL,
    http_method     varchar(8)   NOT NULL,
    path_pattern    varchar(256) NOT NULL,
    risk_class      varchar(8)   NOT NULL,
    reversible      smallint     NOT NULL DEFAULT 0,
    rollback_action_code varchar(64),
    max_batch       integer      NOT NULL DEFAULT 1,
    enabled         smallint     NOT NULL DEFAULT 0,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    deleted         smallint     NOT NULL DEFAULT 0,
    version         integer      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_platform_write_action PRIMARY KEY (action_code),
    CONSTRAINT ck_hub_platform_write_action_method
        CHECK (http_method IN ('POST', 'PUT', 'PATCH', 'DELETE')),
    CONSTRAINT ck_hub_platform_write_action_risk
        CHECK (risk_class IN ('LOW', 'HIGH')),
    CONSTRAINT ck_hub_platform_write_action_reversible CHECK (reversible IN (0, 1)),
    CONSTRAINT ck_hub_platform_write_action_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT ck_hub_platform_write_action_batch CHECK (max_batch >= 1)
);

CREATE INDEX idx_hub_platform_write_action_domain
    ON hub_platform_write_action (domain, enabled);

CREATE TRIGGER trg_hub_platform_write_action_updated_at
    BEFORE UPDATE ON hub_platform_write_action
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- 动作目录只读：写操作只能通过迁移/受控 SQL 维护。
GRANT SELECT ON hub_platform_write_action TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_platform_write_action IS '跨租户写动作目录（OPEN-06 二期 2.1）：全局表，只读';
COMMENT ON COLUMN hub_platform_write_action.path_pattern IS '下游真实路径模板，{xxx} 为单段变量';

-- 首批启用两个动作；其余仅登记、默认关闭。
INSERT INTO hub_platform_write_action
    (action_code, domain, http_method, path_pattern, risk_class, reversible,
     rollback_action_code, max_batch, enabled)
VALUES
    ('iam.user.disable',      'iam',    'PUT',  '/api/hub/v1/admin/users/{id}',            'HIGH', 1, 'iam.user.enable', 1, 1),
    ('iam.user.mfa.reset',    'iam',    'POST', '/api/hub/v1/admin/users/{id}/mfa:reset', 'HIGH', 0, NULL,              1, 1),
    -- 补偿动作：仅供回滚流程内部使用，不作为可直接申请的写动作
    ('iam.user.enable',       'iam',    'PUT',  '/api/hub/v1/admin/users/{id}',            'HIGH', 0, NULL,              1, 0),
    ('iam.session.revoke',    'iam',    'POST', '/api/hub/v1/admin/users/{id}/sessions:revoke', 'HIGH', 0, NULL,        16, 0),
    ('tenant.config.update',  'tenant', 'PUT',  '/api/hub/v1/admin/tenants/{id}',           'HIGH', 0, NULL,              1, 0),
    ('integration.key.rotate','openapi','POST', '/api/hub/v1/admin/openapi/apps/{id}/keys:rotate', 'HIGH', 0, NULL,      1, 0),
    ('finance.voucher.repair','finance','POST', '/api/finance/v1/vouchers/{id}:repair',      'HIGH', 0, NULL,              1, 0)
ON CONFLICT (action_code) DO NOTHING;

-- 2. 写工单：LOW 单人复核 / HIGH 双人复核，窗口内单次使用，可撤销。
CREATE TABLE hub_platform_write_grant (
    id               bigint       NOT NULL,
    target_tenant_id bigint       NOT NULL,
    action_code      varchar(64)  NOT NULL,
    target_filter    jsonb        NOT NULL DEFAULT '{}'::jsonb,
    ticket_no        varchar(64)  NOT NULL,
    reason           varchar(512) NOT NULL,
    risk_class       varchar(8)   NOT NULL,
    approval_policy  varchar(16)  NOT NULL DEFAULT 'DUAL',
    status           varchar(16)  NOT NULL DEFAULT 'PENDING',
    requested_by     bigint       NOT NULL,
    requested_at     timestamptz  NOT NULL DEFAULT now(),
    approved_by      bigint,
    approved_at      timestamptz,
    second_approved_by bigint,
    second_approved_at timestamptz,
    effective_from   timestamptz  NOT NULL,
    effective_to     timestamptz  NOT NULL,
    max_uses         integer      NOT NULL DEFAULT 1,
    used_count       integer      NOT NULL DEFAULT 0,
    revoked_by       bigint,
    revoked_at       timestamptz,
    revoke_reason    varchar(512),
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    deleted          smallint     NOT NULL DEFAULT 0,
    version          integer      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_platform_write_grant PRIMARY KEY (id),
    CONSTRAINT ck_hub_platform_write_grant_risk
        CHECK (risk_class IN ('LOW', 'HIGH')),
    CONSTRAINT ck_hub_platform_write_grant_policy
        CHECK (approval_policy IN ('SINGLE', 'DUAL')),
    CONSTRAINT ck_hub_platform_write_grant_status
        CHECK (status IN ('PENDING', 'APPROVED', 'ACTIVE', 'REJECTED', 'EXPIRED', 'REVOKED', 'CONSUMED')),
    CONSTRAINT ck_hub_platform_write_grant_window
        CHECK (effective_to > effective_from),
    CONSTRAINT ck_hub_platform_write_grant_uses
        CHECK (max_uses >= 1 AND used_count >= 0 AND used_count <= max_uses),
    CONSTRAINT ck_hub_platform_write_grant_ticket CHECK (length(btrim(ticket_no)) > 0),
    CONSTRAINT ck_hub_platform_write_grant_reason CHECK (length(btrim(reason)) > 0)
);

CREATE UNIQUE INDEX uk_hub_platform_write_grant_active
    ON hub_platform_write_grant (target_tenant_id, ticket_no, action_code)
    WHERE status IN ('PENDING', 'APPROVED', 'ACTIVE') AND deleted = 0;
CREATE INDEX idx_hub_platform_write_grant_target
    ON hub_platform_write_grant (target_tenant_id, status, effective_to);
CREATE INDEX idx_hub_platform_write_grant_requester
    ON hub_platform_write_grant (requested_by, requested_at DESC);

CREATE TRIGGER trg_hub_platform_write_grant_updated_at
    BEFORE UPDATE ON hub_platform_write_grant
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE ON hub_platform_write_grant TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_platform_write_grant IS '跨租户写工单（OPEN-06 二期 2.1）：全局表，不启用租户 RLS';
COMMENT ON COLUMN hub_platform_write_grant.target_filter IS '目标对象过滤条件，如 {"user_id": 2005}；空对象表示租户内不限';

-- 3. 审批记录：每一步一条，同一步同一人只允许一次。
CREATE TABLE hub_platform_write_grant_approval (
    id           bigint       NOT NULL,
    grant_id     bigint       NOT NULL,
    step_no      integer      NOT NULL,
    approver_id  bigint       NOT NULL,
    approver_role varchar(32) NOT NULL,
    decision     varchar(16)  NOT NULL,
    comment      varchar(512),
    mfa_at       timestamptz,
    decided_at   timestamptz  NOT NULL DEFAULT now(),
    created_at   timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_hub_platform_write_grant_approval PRIMARY KEY (id),
    CONSTRAINT ck_hub_platform_write_grant_approval_role
        CHECK (approver_role IN ('OPERATOR', 'SECURITY')),
    CONSTRAINT ck_hub_platform_write_grant_approval_decision
        CHECK (decision IN ('APPROVE', 'REJECT'))
);

CREATE UNIQUE INDEX uk_hub_platform_write_grant_approval
    ON hub_platform_write_grant_approval (grant_id, step_no, approver_id);
CREATE INDEX idx_hub_platform_write_grant_approval
    ON hub_platform_write_grant_approval (grant_id, step_no);

GRANT SELECT, INSERT ON hub_platform_write_grant_approval TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_platform_write_grant_approval IS '跨租户写工单审批记录（OPEN-06 二期 2.1）：全局表';

-- 4. 执行记录：网关授权即落初始 FAILED，IAM 成功后回填 before/after 与 SUCCESS。
CREATE TABLE hub_platform_write_execution (
    id               bigint       NOT NULL,
    grant_id         bigint       NOT NULL,
    target_tenant_id bigint       NOT NULL,
    switch_id        varchar(64)  NOT NULL,
    jti              varchar(64)  NOT NULL,
    operator_id      bigint       NOT NULL,
    action_code      varchar(64)  NOT NULL,
    http_method      varchar(8)   NOT NULL,
    path             varchar(512) NOT NULL,
    request_id       varchar(128),
    before_hash      varchar(64),
    after_hash       varchar(64),
    before_snapshot_uri varchar(256),
    reversible       smallint     NOT NULL DEFAULT 0,
    result           varchar(16)  NOT NULL DEFAULT 'FAILED',
    error_msg        varchar(512),
    rollback_of      bigint,
    occurred_at      timestamptz  NOT NULL DEFAULT now(),
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    deleted          smallint     NOT NULL DEFAULT 0,
    version          integer      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_platform_write_execution PRIMARY KEY (id),
    CONSTRAINT ck_hub_platform_write_execution_result
        CHECK (result IN ('SUCCESS', 'FAILED', 'ROLLED_BACK')),
    CONSTRAINT ck_hub_platform_write_execution_reversible CHECK (reversible IN (0, 1))
);

CREATE UNIQUE INDEX uk_hub_platform_write_execution_request
    ON hub_platform_write_execution (request_id) WHERE request_id IS NOT NULL;
CREATE INDEX idx_hub_platform_write_execution_target
    ON hub_platform_write_execution (target_tenant_id, occurred_at DESC);
CREATE INDEX idx_hub_platform_write_execution_grant
    ON hub_platform_write_execution (grant_id);
CREATE INDEX idx_hub_platform_write_execution_operator
    ON hub_platform_write_execution (operator_id, occurred_at DESC);
CREATE INDEX idx_hub_platform_write_execution_jti
    ON hub_platform_write_execution (jti);
CREATE INDEX idx_hub_platform_write_execution_rollback
    ON hub_platform_write_execution (rollback_of);

CREATE TRIGGER trg_hub_platform_write_execution_updated_at
    BEFORE UPDATE ON hub_platform_write_execution
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE ON hub_platform_write_execution TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_platform_write_execution IS '跨租户写执行记录（OPEN-06 二期 2.1）：全局表，单次令牌对应一行';

-- 5. 写开关：只允许受控 SQL 打开，不提供 API。
ALTER TABLE hub_platform_operator
    ADD COLUMN write_enabled smallint NOT NULL DEFAULT 0;

ALTER TABLE hub_platform_operator
    ADD CONSTRAINT ck_hub_platform_operator_write_enabled CHECK (write_enabled IN (0, 1));

COMMENT ON COLUMN hub_platform_operator.write_enabled IS
    '跨租户写开关（OPEN-06 二期 2.1）：仅允许受控 SQL 打开，默认 0；不提供 API 开关';

-- 6. 权限码：request/approve/approve:security/revoke/read/write/rollback。
--    write 只进入写令牌，不授予任何角色；approve:security 只通过角色授予。
INSERT INTO hub_permission (id, code, name, type, domain, sort, deleted)
SELECT base.max_id + v.rn, v.code, v.name, 'API', 'platform', v.sort, 0
  FROM (SELECT COALESCE(max(id), 0) AS max_id FROM hub_permission) base
 CROSS JOIN (VALUES
        (1, 'platform:tenant:write:request', '跨租户写工单申请', 201),
        (2, 'platform:tenant:write:approve', '跨租户写工单审批', 202),
        (3, 'platform:tenant:write:approve:security', '跨租户写工单安全审批', 203),
        (4, 'platform:tenant:write:revoke', '跨租户写工单撤销', 204),
        (5, 'platform:tenant:write:read', '跨租户写工单与执行记录查看', 205),
        (6, 'platform:tenant:write:write', '跨租户写执行（仅写令牌）', 206),
        (7, 'platform:tenant:write:rollback', '跨租户写回滚', 207)
     ) AS v(rn, code, name, sort)
ON CONFLICT (code) DO NOTHING;
