-- 云才 TAL-11 候选人标签字典：平台内置只读 + 租户自维护。
-- 设计约定：
--   1) tenant_id = 0 且 scope = PLATFORM 为平台内置只读字典，所有租户可见；
--   2) 租户自维护标签 scope = TENANT，编码在租户内唯一（软删除后可复用）；
--   3) 候选人 talent_candidate.tags jsonb 列保留，写入时由服务层校验标签名属于字典；
--   4) RLS 策略在回填迁移 V2_0_9 中启用，保证回填不受 RLS 限制。
SET search_path TO fenglin_talent, public;

CREATE TABLE talent_candidate_tag (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    code varchar(64) NOT NULL,
    name varchar(64) NOT NULL,
    color varchar(16),
    category varchar(32),
    scope varchar(16) NOT NULL DEFAULT 'TENANT',
    status varchar(16) NOT NULL DEFAULT 'ACTIVE',
    sort_no int NOT NULL DEFAULT 0,
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);

COMMENT ON TABLE talent_candidate_tag IS '候选人标签字典（平台内置 + 租户自维护）';
COMMENT ON COLUMN talent_candidate_tag.tenant_id IS '租户 ID；0 表示平台内置字典';
COMMENT ON COLUMN talent_candidate_tag.code IS '标签编码，租户内唯一（平台内置在 tenant_id=0 内唯一）';
COMMENT ON COLUMN talent_candidate_tag.name IS '标签名称，候选人 jsonb 中存同名文本';
COMMENT ON COLUMN talent_candidate_tag.scope IS '归属：PLATFORM 平台内置只读 / TENANT 租户自维护';
COMMENT ON COLUMN talent_candidate_tag.status IS '状态：ACTIVE/INACTIVE';

CREATE UNIQUE INDEX uk_candidate_tag_code ON talent_candidate_tag (tenant_id, code) WHERE deleted = 0;
CREATE INDEX idx_candidate_tag_scope ON talent_candidate_tag (tenant_id, scope, status);

-- 平台内置只读字典（tenant_id=0）：通用招聘标签，租户不可改删。
INSERT INTO talent_candidate_tag
    (id, tenant_id, code, name, color, category, scope, status, sort_no, created_by)
VALUES (900000000000000001, 0, 'KEY_TALENT', '重点人才', '#F56C6C', 'RECRUIT', 'PLATFORM', 'ACTIVE', 10, 0),
       (900000000000000002, 0, 'URGENT', '急聘', '#E6A23C', 'RECRUIT', 'PLATFORM', 'ACTIVE', 20, 0),
       (900000000000000003, 0, 'REFERRAL', '内推', '#67C23A', 'RECRUIT', 'PLATFORM', 'ACTIVE', 30, 0),
       (900000000000000004, 0, 'RESERVE', '储备人才', '#409EFF', 'RECRUIT', 'PLATFORM', 'ACTIVE', 40, 0),
       (900000000000000005, 0, 'HIGH_POTENTIAL', '高潜', '#909399', 'RECRUIT', 'PLATFORM', 'ACTIVE', 50, 0),
       (900000000000000006, 0, 'REVIEW', '待复核', '#B88230', 'RECRUIT', 'PLATFORM', 'ACTIVE', 60, 0)
ON CONFLICT DO NOTHING;

GRANT SELECT, INSERT, UPDATE, DELETE ON talent_candidate_tag TO fl_talent_app;
