-- TAL-14 薪酬发放批次：银行代发文件、人工回单、个税累计预扣、凭证草稿
-- 设计约定：
--   1) 发放批次由已审批发放单生成，一人一条明细；批次内保存银行账户快照，后续员工换卡不影响历史批次；
--   2) 银行代发文件只导出批次快照，不做银企直连；导出记录文件名与 SHA-256 便于回单核对；
--   3) 回单人工登记，全部成功才把发放单置 PAID、周期置 CLOSED；部分失败保留批次可追溯；
--   4) 个税按居民个人工资薪金累计预扣法本地计算，累计口径取同一纳税年度已核算记录；
--   5) 凭证草稿通过财务域内部接口生成，不绕过财务账套与期间校验，不做自动过账。
SET search_path TO fenglin_talent, public;

ALTER TABLE talent_payroll_record ADD COLUMN IF NOT EXISTS taxable_income numeric(18, 2) NOT NULL DEFAULT 0;
ALTER TABLE talent_payroll_record ADD COLUMN IF NOT EXISTS tax_amount numeric(18, 2) NOT NULL DEFAULT 0;
COMMENT ON COLUMN talent_payroll_record.taxable_income IS '本期计税收入（应税收入项合计）';
COMMENT ON COLUMN talent_payroll_record.tax_amount IS '本期个人所得税（累计预扣法计算）';

CREATE SEQUENCE IF NOT EXISTS talent_pay_batch_no_seq AS bigint START WITH 1 INCREMENT BY 1;
GRANT USAGE, SELECT ON SEQUENCE talent_pay_batch_no_seq TO fl_talent_app;

CREATE TABLE IF NOT EXISTS talent_employee_bank_account (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    employee_id bigint NOT NULL,
    account_name varchar(128) NOT NULL,
    bank_name varchar(128) NOT NULL,
    account_no_enc varchar(512) NOT NULL,
    account_no_hash char(64) NOT NULL,
    account_no_masked varchar(64) NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'ACTIVE',
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);
COMMENT ON TABLE talent_employee_bank_account IS '员工代发工资银行账户（账号密文存储，列表只回脱敏值）';
COMMENT ON COLUMN talent_employee_bank_account.account_no_masked IS '脱敏账号：保留前 4 位与后 4 位';
COMMENT ON COLUMN talent_employee_bank_account.status IS 'ACTIVE/DISABLED';

CREATE UNIQUE INDEX IF NOT EXISTS uk_emp_bank_account_active
    ON talent_employee_bank_account (tenant_id, employee_id) WHERE status = 'ACTIVE' AND deleted = 0;
CREATE INDEX IF NOT EXISTS idx_emp_bank_account_hash ON talent_employee_bank_account (tenant_id, account_no_hash);

CREATE TABLE IF NOT EXISTS talent_pay_batch (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    batch_no varchar(32) NOT NULL,
    slip_id bigint NOT NULL,
    period_id bigint NOT NULL,
    batch_status varchar(24) NOT NULL DEFAULT 'CREATED',
    employee_count int NOT NULL DEFAULT 0,
    gross_total numeric(18, 2) NOT NULL DEFAULT 0,
    tax_total numeric(18, 2) NOT NULL DEFAULT 0,
    other_deduction_total numeric(18, 2) NOT NULL DEFAULT 0,
    net_total numeric(18, 2) NOT NULL DEFAULT 0,
    bank_code varchar(32),
    file_name varchar(128),
    file_sha256 char(64),
    exported_at timestamptz,
    exported_by bigint,
    voucher_id bigint,
    voucher_status varchar(24),
    receipt_ref varchar(64),
    receipt_date date,
    receipt_at timestamptz,
    receipt_by bigint,
    remark varchar(512),
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);
COMMENT ON TABLE talent_pay_batch IS '薪资发放批次（银行代发文件与人工回单）';
COMMENT ON COLUMN talent_pay_batch.batch_status IS
    'CREATED 已创建 / EXPORTED 已导出代发文件 / RECEIPT_REGISTERED 回单全部成功 / RECEIPT_PARTIAL 回单部分失败';
COMMENT ON COLUMN talent_pay_batch.tax_total IS '本期代扣个人所得税合计';
COMMENT ON COLUMN talent_pay_batch.other_deduction_total IS '除个税外的其他扣款合计';
COMMENT ON COLUMN talent_pay_batch.voucher_id IS '财务域凭证草稿 ID（跨服务引用，不建外键）';
COMMENT ON COLUMN talent_pay_batch.voucher_status IS '凭证草稿状态快照：DRAFT/POSTED 等';

CREATE UNIQUE INDEX IF NOT EXISTS uk_pay_batch_no ON talent_pay_batch (tenant_id, batch_no) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_pay_batch_slip ON talent_pay_batch (tenant_id, slip_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pay_batch_status ON talent_pay_batch (tenant_id, batch_status);

CREATE TABLE IF NOT EXISTS talent_pay_batch_item (
    id bigint PRIMARY KEY,
    tenant_id bigint NOT NULL,
    batch_id bigint NOT NULL,
    employee_id bigint NOT NULL,
    employee_name varchar(128),
    bank_name varchar(128),
    account_name varchar(128),
    account_no_enc varchar(512),
    account_no_masked varchar(64),
    gross_pay numeric(18, 2) NOT NULL DEFAULT 0,
    tax_amount numeric(18, 2) NOT NULL DEFAULT 0,
    other_deduction numeric(18, 2) NOT NULL DEFAULT 0,
    net_pay numeric(18, 2) NOT NULL DEFAULT 0,
    item_status varchar(16) NOT NULL DEFAULT 'PENDING',
    failure_reason varchar(256),
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz,
    deleted smallint NOT NULL DEFAULT 0,
    version int NOT NULL DEFAULT 0
);
COMMENT ON TABLE talent_pay_batch_item IS '发放批次明细（银行账户与金额快照）';
COMMENT ON COLUMN talent_pay_batch_item.item_status IS 'PENDING/SUCCESS/FAILED';
COMMENT ON COLUMN talent_pay_batch_item.account_no_enc IS '代发账号密文快照，仅导出文件时解密';

CREATE UNIQUE INDEX IF NOT EXISTS uk_pay_batch_item_emp
    ON talent_pay_batch_item (tenant_id, batch_id, employee_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_pay_batch_item_batch ON talent_pay_batch_item (tenant_id, batch_id);

ALTER TABLE talent_employee_bank_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE talent_employee_bank_account FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_talent_emp_bank_tenant ON talent_employee_bank_account;
CREATE POLICY p_talent_emp_bank_tenant ON talent_employee_bank_account
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

ALTER TABLE talent_pay_batch ENABLE ROW LEVEL SECURITY;
ALTER TABLE talent_pay_batch FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_talent_pay_batch_tenant ON talent_pay_batch;
CREATE POLICY p_talent_pay_batch_tenant ON talent_pay_batch
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

ALTER TABLE talent_pay_batch_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE talent_pay_batch_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_talent_pay_batch_item_tenant ON talent_pay_batch_item;
CREATE POLICY p_talent_pay_batch_item_tenant ON talent_pay_batch_item
    USING (tenant_id = current_tenant_id()) WITH CHECK (tenant_id = current_tenant_id());

DROP TRIGGER IF EXISTS trg_talent_emp_bank_updated ON talent_employee_bank_account;
CREATE TRIGGER trg_talent_emp_bank_updated BEFORE UPDATE ON talent_employee_bank_account
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

DROP TRIGGER IF EXISTS trg_talent_pay_batch_updated ON talent_pay_batch;
CREATE TRIGGER trg_talent_pay_batch_updated BEFORE UPDATE ON talent_pay_batch
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

DROP TRIGGER IF EXISTS trg_talent_pay_batch_item_updated ON talent_pay_batch_item;
CREATE TRIGGER trg_talent_pay_batch_item_updated BEFORE UPDATE ON talent_pay_batch_item
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

GRANT SELECT, INSERT, UPDATE, DELETE ON talent_employee_bank_account, talent_pay_batch, talent_pay_batch_item
    TO fl_talent_app;
