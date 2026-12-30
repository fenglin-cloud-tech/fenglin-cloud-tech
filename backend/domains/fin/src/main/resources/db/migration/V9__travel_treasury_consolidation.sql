-- 商旅与差旅（FL-FIN-02）、资金与银企（FL-FIN-06）、集团合并（FL-FIN-09）P2 表结构。
-- 全部业务表带 tenant_id，PostgreSQL 环境由 V103__rls_travel_treasury_consolidation.sql
-- 启用行级安全。差旅回写费用只生成待报销单（fin_travel_expense_pending），
-- 不直接写费用域（EXP）表；付款不直接改银行账户余额以外的资金域数据。

-- ---------------------------------------------------------------- 商旅与差旅

-- 差旅标准：职级 × 城市档位 × 淡旺季，给出住宿、餐补、交通舱位与市内交通限额。
CREATE TABLE fin_travel_standard (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    grade                 VARCHAR(16)    NOT NULL,
    city_tier             VARCHAR(8)     NOT NULL,
    season                VARCHAR(8)     NOT NULL,
    hotel_limit           DECIMAL(20, 4) NOT NULL,
    meal_allowance        DECIMAL(20, 4) NOT NULL,
    transport_class       VARCHAR(16)    NOT NULL,
    local_transport_limit DECIMAL(20, 4) NOT NULL,
    effective_from        DATE,
    status                VARCHAR(16)    NOT NULL,
    created_at            TIMESTAMP      NOT NULL,
    updated_at            TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_travel_standard
    ON fin_travel_standard (tenant_id, grade, city_tier, season);

-- 出差申请：草稿 → 提交 → 批准/驳回；批准后发布 fl.fin.travel.approved.v1。
CREATE TABLE fin_travel_request (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    request_no       VARCHAR(40)    NOT NULL,
    applicant_id     VARCHAR(64)    NOT NULL,
    applicant_name   VARCHAR(64),
    department       VARCHAR(64),
    cost_center      VARCHAR(64),
    destination_city VARCHAR(64)    NOT NULL,
    city_tier        VARCHAR(8)     NOT NULL,
    start_date       DATE           NOT NULL,
    end_date         DATE           NOT NULL,
    days             INT            NOT NULL,
    purpose          VARCHAR(500),
    grade            VARCHAR(16)    NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    estimated_amount DECIMAL(20, 4) NOT NULL,
    currency         VARCHAR(8)     NOT NULL,
    reject_reason    VARCHAR(500),
    submitted_at     TIMESTAMP,
    approved_by      VARCHAR(64),
    approved_by_name VARCHAR(64),
    approved_at      TIMESTAMP,
    cancelled_at     TIMESTAMP,
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_travel_request_no ON fin_travel_request (tenant_id, request_no);
CREATE INDEX idx_fin_travel_request_status ON fin_travel_request (tenant_id, status, start_date);

-- 协议价库（mock 供应商协议）：供应商 × 产品 × 城市 × 舱位/房型/车型。
CREATE TABLE fin_travel_agreement (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    supplier_code   VARCHAR(32)    NOT NULL,
    supplier_name   VARCHAR(128)   NOT NULL,
    product_type    VARCHAR(16)    NOT NULL,
    city            VARCHAR(64),
    grade           VARCHAR(16),
    agreement_price DECIMAL(20, 4) NOT NULL,
    currency        VARCHAR(8)     NOT NULL,
    valid_from      DATE,
    valid_to        DATE,
    status          VARCHAR(16)    NOT NULL,
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_travel_agreement
    ON fin_travel_agreement (tenant_id, supplier_code, product_type, city, grade);

-- 机票/酒店/用车预订：协议价标记、改签次数与取消原因。
CREATE TABLE fin_travel_booking (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    booking_no      VARCHAR(40)    NOT NULL,
    request_id      VARCHAR(40)    NOT NULL,
    request_no      VARCHAR(40)    NOT NULL,
    booking_type    VARCHAR(16)    NOT NULL,
    supplier_code   VARCHAR(32)    NOT NULL,
    supplier_name   VARCHAR(128)   NOT NULL,
    agreement_price BOOLEAN        NOT NULL,
    unit_price      DECIMAL(20, 4) NOT NULL,
    quantity        DECIMAL(10, 2) NOT NULL,
    amount          DECIMAL(20, 4) NOT NULL,
    currency        VARCHAR(8)     NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    external_ref    VARCHAR(64),
    booked_at       TIMESTAMP      NOT NULL,
    changed_at      TIMESTAMP,
    cancelled_at    TIMESTAMP,
    cancel_reason   VARCHAR(500),
    change_count    INT            NOT NULL,
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_travel_booking_no ON fin_travel_booking (tenant_id, booking_no);
CREATE INDEX idx_fin_travel_booking_request ON fin_travel_booking (tenant_id, request_id);
CREATE INDEX idx_fin_travel_booking_booked ON fin_travel_booking (tenant_id, booked_at);

-- 月度对账单与供应商对账明细。
CREATE TABLE fin_travel_statement (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    statement_no     VARCHAR(40)    NOT NULL,
    period_no        VARCHAR(7)     NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    booking_count    INT            NOT NULL,
    total_amount     DECIMAL(20, 4) NOT NULL,
    reconciled_amount DECIMAL(20, 4) NOT NULL,
    currency         VARCHAR(8)     NOT NULL,
    generated_at     TIMESTAMP      NOT NULL,
    confirmed_at     TIMESTAMP,
    confirmed_by     VARCHAR(64),
    confirmed_by_name VARCHAR(64),
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_travel_statement_period ON fin_travel_statement (tenant_id, period_no);

CREATE TABLE fin_travel_statement_line (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    statement_id      VARCHAR(40)    NOT NULL,
    line_no           INT            NOT NULL,
    supplier_code     VARCHAR(32)    NOT NULL,
    supplier_name     VARCHAR(128)   NOT NULL,
    booking_count     INT            NOT NULL,
    amount            DECIMAL(20, 4) NOT NULL,
    reconciled_amount DECIMAL(20, 4) NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    created_at        TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_travel_statement_line ON fin_travel_statement_line (tenant_id,
                                                                        statement_id);

-- 待报销单：月度对账确认后生成，由费用域拉取生成正式报销单，本域不写 EXP 表。
CREATE TABLE fin_travel_expense_pending (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    statement_id   VARCHAR(40)    NOT NULL,
    booking_id     VARCHAR(40)    NOT NULL,
    request_id     VARCHAR(40)    NOT NULL,
    applicant_id   VARCHAR(64)    NOT NULL,
    applicant_name VARCHAR(64),
    department     VARCHAR(64),
    cost_center    VARCHAR(64),
    category       VARCHAR(32)    NOT NULL,
    amount         DECIMAL(20, 4) NOT NULL,
    currency       VARCHAR(8)     NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    expense_ref    VARCHAR(64),
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_travel_expense_pending
    ON fin_travel_expense_pending (tenant_id, booking_id);
CREATE INDEX idx_fin_travel_expense_pending_status
    ON fin_travel_expense_pending (tenant_id, status);

-- ---------------------------------------------------------------- 资金与银企

CREATE TABLE fin_bank_account (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    account_no      VARCHAR(64)    NOT NULL,
    account_name    VARCHAR(128)   NOT NULL,
    bank_name       VARCHAR(128)   NOT NULL,
    bank_code       VARCHAR(32),
    account_type    VARCHAR(16)    NOT NULL,
    currency        VARCHAR(8)     NOT NULL,
    entity_code     VARCHAR(64),
    opening_balance DECIMAL(20, 4) NOT NULL,
    current_balance DECIMAL(20, 4) NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_bank_account_no ON fin_bank_account (tenant_id, account_no);
CREATE INDEX idx_fin_bank_account_status ON fin_bank_account (tenant_id, status);

-- 资金计划：周/月滚动，明细区分流入/流出。
CREATE TABLE fin_fund_plan (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    plan_no          VARCHAR(40)    NOT NULL,
    name             VARCHAR(128)   NOT NULL,
    period_type      VARCHAR(16)    NOT NULL,
    period_no        VARCHAR(16)    NOT NULL,
    entity_code      VARCHAR(64),
    currency         VARCHAR(8)     NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    inflow_total     DECIMAL(20, 4) NOT NULL,
    outflow_total    DECIMAL(20, 4) NOT NULL,
    net_amount       DECIMAL(20, 4) NOT NULL,
    description      VARCHAR(500),
    created_by       VARCHAR(64)    NOT NULL,
    created_by_name  VARCHAR(64),
    submitted_at     TIMESTAMP,
    approved_by      VARCHAR(64),
    approved_by_name VARCHAR(64),
    approved_at      TIMESTAMP,
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_fund_plan_no ON fin_fund_plan (tenant_id, plan_no);
CREATE INDEX idx_fin_fund_plan_period ON fin_fund_plan (tenant_id, period_type, period_no);

CREATE TABLE fin_fund_plan_item (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    plan_id       VARCHAR(40)    NOT NULL,
    line_no       INT            NOT NULL,
    direction     VARCHAR(8)     NOT NULL,
    category      VARCHAR(32)    NOT NULL,
    expected_date DATE           NOT NULL,
    amount        DECIMAL(20, 4) NOT NULL,
    account_id    VARCHAR(40),
    description   VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_fund_plan_item ON fin_fund_plan_item (tenant_id, plan_id);

-- 收付款指令：提交后由银企直联适配器执行，执行结果（mock 报文）落库并发布事件。
CREATE TABLE fin_payment_instruction (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    instruction_no    VARCHAR(40)    NOT NULL,
    plan_id           VARCHAR(40),
    direction         VARCHAR(8)     NOT NULL,
    account_id        VARCHAR(40)    NOT NULL,
    account_no        VARCHAR(64)    NOT NULL,
    counterpart_name  VARCHAR(128)   NOT NULL,
    amount            DECIMAL(20, 4) NOT NULL,
    currency          VARCHAR(8)     NOT NULL,
    method            VARCHAR(16)    NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    bank_ref          VARCHAR(64),
    bank_message      VARCHAR(2000),
    fail_reason       VARCHAR(500),
    executed_at       TIMESTAMP,
    executed_by       VARCHAR(64),
    executed_by_name  VARCHAR(64),
    created_by        VARCHAR(64)    NOT NULL,
    created_by_name   VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_payment_instruction_no
    ON fin_payment_instruction (tenant_id, instruction_no);
CREATE INDEX idx_fin_payment_instruction_status
    ON fin_payment_instruction (tenant_id, status, created_at);

-- 资金归集：主账户 + 成员账户，按保留余额阈值上划。
CREATE TABLE fin_cash_pool (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    pool_no          VARCHAR(40)    NOT NULL,
    name             VARCHAR(128)   NOT NULL,
    main_account_id  VARCHAR(40)    NOT NULL,
    threshold_amount DECIMAL(20, 4) NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_cash_pool_no ON fin_cash_pool (tenant_id, pool_no);

CREATE TABLE fin_cash_pool_member (
    id         VARCHAR(40) PRIMARY KEY,
    tenant_id  VARCHAR(32) NOT NULL,
    pool_id    VARCHAR(40) NOT NULL,
    account_id VARCHAR(40) NOT NULL,
    created_at TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_fin_cash_pool_member ON fin_cash_pool_member (tenant_id, pool_id,
                                                                    account_id);

CREATE TABLE fin_cash_sweep (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    pool_id         VARCHAR(40)    NOT NULL,
    from_account_id VARCHAR(40)    NOT NULL,
    to_account_id   VARCHAR(40)    NOT NULL,
    amount          DECIMAL(20, 4) NOT NULL,
    currency        VARCHAR(8)     NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    swept_at        TIMESTAMP      NOT NULL,
    created_at      TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_cash_sweep_pool ON fin_cash_sweep (tenant_id, pool_id, swept_at);

-- 票据管理：银行承兑/商业承兑/支票，收到与开出两个方向。
CREATE TABLE fin_bill (
    id         VARCHAR(40)    PRIMARY KEY,
    tenant_id  VARCHAR(32)    NOT NULL,
    bill_no    VARCHAR(64)    NOT NULL,
    bill_type  VARCHAR(24)    NOT NULL,
    direction  VARCHAR(8)     NOT NULL,
    drawer     VARCHAR(128)   NOT NULL,
    amount     DECIMAL(20, 4) NOT NULL,
    currency   VARCHAR(8)     NOT NULL,
    issue_date DATE           NOT NULL,
    due_date   DATE           NOT NULL,
    status     VARCHAR(16)    NOT NULL,
    account_id VARCHAR(40),
    remark     VARCHAR(500),
    created_at TIMESTAMP      NOT NULL,
    updated_at TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_bill_no ON fin_bill (tenant_id, bill_no);
CREATE INDEX idx_fin_bill_status ON fin_bill (tenant_id, status, due_date);

-- ---------------------------------------------------------------- 集团合并

-- 合并架构：法人主体、上级主体、持股比例、合并方法（FULL/EQUITY/NONE）与投资成本。
CREATE TABLE fin_group_entity (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    code                  VARCHAR(64)    NOT NULL,
    name                  VARCHAR(128)   NOT NULL,
    parent_code           VARCHAR(64),
    ownership_pct         DECIMAL(9, 4)  NOT NULL,
    consolidation_method  VARCHAR(16)    NOT NULL,
    investment_amount     DECIMAL(20, 4) NOT NULL,
    currency              VARCHAR(8)     NOT NULL,
    status                VARCHAR(16)    NOT NULL,
    sort_order            INT            NOT NULL,
    created_at            TIMESTAMP      NOT NULL,
    updated_at            TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_group_entity_code ON fin_group_entity (tenant_id, code);

-- 主体报表数：statement=BS/PL/CF，section 为报表小节，caliber 为披露口径。
CREATE TABLE fin_entity_figure (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    entity_id   VARCHAR(40)    NOT NULL,
    period_no   VARCHAR(7)     NOT NULL,
    statement   VARCHAR(16)    NOT NULL,
    section     VARCHAR(32)    NOT NULL,
    line_code   VARCHAR(16)    NOT NULL,
    line_name   VARCHAR(128)   NOT NULL,
    caliber     VARCHAR(16)    NOT NULL,
    amount      DECIMAL(20, 4) NOT NULL,
    created_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_entity_figure
    ON fin_entity_figure (tenant_id, entity_id, period_no, statement, line_code, caliber);
CREATE INDEX idx_fin_entity_figure_period
    ON fin_entity_figure (tenant_id, period_no, statement);

-- 内部交易：交易双方、类型、金额与交易对手确认金额（用于往来对账）。
CREATE TABLE fin_internal_transaction (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    period_no          VARCHAR(7)     NOT NULL,
    transaction_no     VARCHAR(40)    NOT NULL,
    from_entity_id     VARCHAR(40)    NOT NULL,
    to_entity_id       VARCHAR(40)    NOT NULL,
    transaction_type   VARCHAR(16)    NOT NULL,
    amount             DECIMAL(20, 4) NOT NULL,
    counterparty_amount DECIMAL(20, 4) NOT NULL,
    currency           VARCHAR(8)     NOT NULL,
    revenue_account    VARCHAR(16),
    cost_account       VARCHAR(16),
    receivable_account VARCHAR(16),
    payable_account    VARCHAR(16),
    status             VARCHAR(16)    NOT NULL,
    description        VARCHAR(500),
    created_at         TIMESTAMP      NOT NULL,
    updated_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_internal_transaction_no
    ON fin_internal_transaction (tenant_id, transaction_no);
CREATE INDEX idx_fin_internal_transaction_period
    ON fin_internal_transaction (tenant_id, period_no, status);

-- 内部往来对账结果：按期间 + 交易双方汇总，差异为 0 记为 MATCHED。
CREATE TABLE fin_internal_reconciliation (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    period_no          VARCHAR(7)     NOT NULL,
    from_entity_id     VARCHAR(40)    NOT NULL,
    to_entity_id       VARCHAR(40)    NOT NULL,
    our_amount         DECIMAL(20, 4) NOT NULL,
    counterparty_amount DECIMAL(20, 4) NOT NULL,
    difference         DECIMAL(20, 4) NOT NULL,
    status             VARCHAR(16)    NOT NULL,
    reconciled_at      TIMESTAMP      NOT NULL,
    created_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_internal_reconciliation
    ON fin_internal_reconciliation (tenant_id, period_no, from_entity_id, to_entity_id);

-- 抵消分录：借贷成对，并记录借贷两腿所属报表/小节/报表行，便于合并报表按行汇总。
CREATE TABLE fin_elimination_entry (
    id                       VARCHAR(40)    PRIMARY KEY,
    tenant_id                VARCHAR(32)    NOT NULL,
    run_id                   VARCHAR(40)    NOT NULL,
    period_no                VARCHAR(7)     NOT NULL,
    elimination_type         VARCHAR(24)    NOT NULL,
    line_no                  INT            NOT NULL,
    debit_account            VARCHAR(16)    NOT NULL,
    debit_account_name       VARCHAR(128)   NOT NULL,
    credit_account           VARCHAR(16)    NOT NULL,
    credit_account_name      VARCHAR(128)   NOT NULL,
    amount                   DECIMAL(20, 4) NOT NULL,
    debit_statement          VARCHAR(16)    NOT NULL,
    debit_section            VARCHAR(32)    NOT NULL,
    debit_line_code          VARCHAR(16)    NOT NULL,
    debit_line_name          VARCHAR(128)   NOT NULL,
    credit_statement         VARCHAR(16)    NOT NULL,
    credit_section           VARCHAR(32)    NOT NULL,
    credit_line_code         VARCHAR(16)    NOT NULL,
    credit_line_name         VARCHAR(128)   NOT NULL,
    source_ref               VARCHAR(64),
    description              VARCHAR(500),
    created_at               TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_elimination_entry_run ON fin_elimination_entry (tenant_id, run_id);

-- 合并批次：一次运行生成一套合并报表，保留口径列表与汇总数。
CREATE TABLE fin_consolidation_run (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    run_no            VARCHAR(40)    NOT NULL,
    period_no         VARCHAR(7)     NOT NULL,
    calibers          VARCHAR(128)   NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    entity_count      INT            NOT NULL,
    elimination_count INT            NOT NULL,
    total_assets      DECIMAL(20, 4) NOT NULL,
    total_liabilities DECIMAL(20, 4) NOT NULL,
    total_equity      DECIMAL(20, 4) NOT NULL,
    revenue           DECIMAL(20, 4) NOT NULL,
    profit            DECIMAL(20, 4) NOT NULL,
    started_at        TIMESTAMP      NOT NULL,
    completed_at      TIMESTAMP,
    completed_by      VARCHAR(64),
    completed_by_name VARCHAR(64),
    remark            VARCHAR(500),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_consolidation_run_no ON fin_consolidation_run (tenant_id, run_no);
CREATE INDEX idx_fin_consolidation_run_period
    ON fin_consolidation_run (tenant_id, period_no, status);

-- 合并报表行：主体合计、抵消额与合并数分列，按口径披露。
CREATE TABLE fin_consolidation_statement (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    run_id              VARCHAR(40)    NOT NULL,
    period_no           VARCHAR(7)     NOT NULL,
    statement           VARCHAR(16)    NOT NULL,
    section             VARCHAR(32)    NOT NULL,
    line_code           VARCHAR(16)    NOT NULL,
    line_name           VARCHAR(128)   NOT NULL,
    caliber             VARCHAR(16)    NOT NULL,
    entity_amount       DECIMAL(20, 4) NOT NULL,
    eliminated_amount   DECIMAL(20, 4) NOT NULL,
    consolidated_amount DECIMAL(20, 4) NOT NULL,
    created_at          TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_consolidation_statement_run
    ON fin_consolidation_statement (tenant_id, run_id, statement, caliber);
