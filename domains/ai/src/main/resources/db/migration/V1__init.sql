-- 丰麟云数据·智能预测与 AI 应用（FL-DAI-04）P2：预测、风险预警、智能审单与受限问答。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V100__ai_rls.sql 启用并强制行级安全。
-- 报表、指标资产与看板归数据域（fl-biz-bi），本域只引用 BI 指标编码与口径版本，
-- 不复制指标定义、报表数据与看板快照；历史经营序列（ai_observation）由来源域同步写入，
-- 本域只读，预测结果、风险评分、审单建议与问答记录为本域产物。
-- 时间统一 TIMESTAMP；金额 DECIMAL(20,2)；比率 DECIMAL(10,4)。

-- ---------------------------------------------------------------- 预测

CREATE TABLE ai_model_profile (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    code               VARCHAR(40)   NOT NULL,
    name               VARCHAR(120)  NOT NULL,
    target_type        VARCHAR(16)   NOT NULL,
    algorithm          VARCHAR(32)   NOT NULL,
    window_size        INT           NOT NULL,
    alpha              DECIMAL(6,4)  NOT NULL,
    confidence_level   DECIMAL(5,4)  NOT NULL,
    min_history_points INT           NOT NULL,
    status             VARCHAR(16)   NOT NULL,
    description        VARCHAR(500),
    model_version      INT           NOT NULL,
    updated_by         VARCHAR(64),
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_model_profile_code ON ai_model_profile (tenant_id, code);
CREATE INDEX idx_ai_model_profile_target ON ai_model_profile (tenant_id, target_type, status);

CREATE TABLE ai_observation (
    id            VARCHAR(64)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    series_type   VARCHAR(16)   NOT NULL,
    subject_type  VARCHAR(16)   NOT NULL,
    subject_id    VARCHAR(40)   NOT NULL,
    subject_name  VARCHAR(120),
    period        VARCHAR(7)    NOT NULL,
    actual_value  DECIMAL(20,2) NOT NULL,
    currency      VARCHAR(8),
    source_domain VARCHAR(32),
    synced_at     TIMESTAMP,
    created_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_observation_point
    ON ai_observation (tenant_id, series_type, subject_type, subject_id, period);
CREATE INDEX idx_ai_observation_series
    ON ai_observation (tenant_id, series_type, subject_id, period);

CREATE TABLE ai_forecast_run (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    run_no           VARCHAR(40)   NOT NULL,
    target_type      VARCHAR(16)   NOT NULL,
    subject_type     VARCHAR(16)   NOT NULL,
    subject_id       VARCHAR(40)   NOT NULL,
    subject_name     VARCHAR(120),
    algorithm        VARCHAR(32)   NOT NULL,
    model_code       VARCHAR(40),
    horizon          INT           NOT NULL,
    period_from      VARCHAR(7)    NOT NULL,
    period_to        VARCHAR(7)    NOT NULL,
    history_points   INT           NOT NULL,
    backtest_points  INT           NOT NULL,
    confidence_level DECIMAL(5,4)  NOT NULL,
    mape             DECIMAL(10,4),
    bias_rate        DECIMAL(10,4),
    accuracy_rate    DECIMAL(10,4),
    backtest_json    VARCHAR(4000),
    parameters_json  VARCHAR(2000),
    status           VARCHAR(16)   NOT NULL,
    triggered_by     VARCHAR(16)   NOT NULL,
    source_run_id    VARCHAR(40),
    operator_id      VARCHAR(64),
    operator_name    VARCHAR(64),
    created_at       TIMESTAMP     NOT NULL,
    completed_at     TIMESTAMP
);

CREATE UNIQUE INDEX uk_ai_forecast_run_no ON ai_forecast_run (tenant_id, run_no);
CREATE INDEX idx_ai_forecast_run_subject
    ON ai_forecast_run (tenant_id, target_type, subject_id, created_at);

CREATE TABLE ai_forecast_point (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    run_id         VARCHAR(40)   NOT NULL,
    period         VARCHAR(7)    NOT NULL,
    forecast_value DECIMAL(20,2) NOT NULL,
    lower_bound    DECIMAL(20,2) NOT NULL,
    upper_bound    DECIMAL(20,2) NOT NULL,
    actual_value   DECIMAL(20,2),
    created_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_forecast_point ON ai_forecast_point (tenant_id, run_id, period);

-- ---------------------------------------------------------------- 风险预警

CREATE TABLE ai_risk_model (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    code           VARCHAR(40)  NOT NULL,
    name           VARCHAR(120) NOT NULL,
    risk_type      VARCHAR(24)  NOT NULL,
    weights_json   VARCHAR(2000),
    thresholds_json VARCHAR(2000),
    status         VARCHAR(16)  NOT NULL,
    description    VARCHAR(500),
    model_version  INT          NOT NULL,
    updated_by     VARCHAR(64),
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_ai_risk_model_code ON ai_risk_model (tenant_id, code);

CREATE TABLE ai_churn_score (
    id                  VARCHAR(40)   PRIMARY KEY,
    tenant_id           VARCHAR(32)   NOT NULL,
    customer_id         VARCHAR(40)   NOT NULL,
    customer_name       VARCHAR(120)  NOT NULL,
    region              VARCHAR(32),
    level               VARCHAR(8)    NOT NULL,
    score               DECIMAL(6,2)  NOT NULL,
    activity_score      DECIMAL(6,2)  NOT NULL,
    frequency_score     DECIMAL(6,2)  NOT NULL,
    decline_score       DECIMAL(6,2)  NOT NULL,
    complaint_score     DECIMAL(6,2)  NOT NULL,
    order_count_recent  INT           NOT NULL,
    order_count_previous INT          NOT NULL,
    amount_recent       DECIMAL(20,2) NOT NULL,
    amount_previous     DECIMAL(20,2) NOT NULL,
    complaint_count     INT           NOT NULL,
    ticket_count        INT           NOT NULL,
    last_order_period   VARCHAR(7)    NOT NULL,
    features_json       VARCHAR(4000),
    model_code          VARCHAR(40)   NOT NULL,
    evaluated_at        TIMESTAMP     NOT NULL,
    created_at          TIMESTAMP     NOT NULL,
    updated_at          TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_churn_customer ON ai_churn_score (tenant_id, customer_id);
CREATE INDEX idx_ai_churn_level ON ai_churn_score (tenant_id, level, score);

CREATE TABLE ai_anomaly_point (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    series_type    VARCHAR(16)   NOT NULL,
    subject_id     VARCHAR(40)   NOT NULL,
    subject_name   VARCHAR(120),
    period         VARCHAR(7)    NOT NULL,
    actual_value   DECIMAL(20,2) NOT NULL,
    expected_value DECIMAL(20,2) NOT NULL,
    deviation_rate DECIMAL(10,4) NOT NULL,
    zscore         DECIMAL(10,4) NOT NULL,
    direction      VARCHAR(8)    NOT NULL,
    severity       VARCHAR(8)    NOT NULL,
    method         VARCHAR(24)   NOT NULL,
    detected_at    TIMESTAMP     NOT NULL,
    created_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_anomaly_point
    ON ai_anomaly_point (tenant_id, series_type, subject_id, period);
CREATE INDEX idx_ai_anomaly_severity
    ON ai_anomaly_point (tenant_id, severity, detected_at);

CREATE TABLE ai_risk_alert (
    id           VARCHAR(40)   PRIMARY KEY,
    tenant_id    VARCHAR(32)   NOT NULL,
    alert_no     VARCHAR(40)   NOT NULL,
    risk_type    VARCHAR(24)   NOT NULL,
    source_id    VARCHAR(40),
    subject_id   VARCHAR(40)   NOT NULL,
    subject_name VARCHAR(120),
    level        VARCHAR(8)    NOT NULL,
    title        VARCHAR(200)  NOT NULL,
    detail       VARCHAR(1000),
    status       VARCHAR(16)   NOT NULL,
    detected_at  TIMESTAMP     NOT NULL,
    acked_by     VARCHAR(64),
    acked_at     TIMESTAMP,
    created_at   TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_risk_alert_no ON ai_risk_alert (tenant_id, alert_no);

-- ---------------------------------------------------------------- 智能审单

CREATE TABLE ai_review_rule (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    code            VARCHAR(40)   NOT NULL,
    name            VARCHAR(120)  NOT NULL,
    doc_type        VARCHAR(16)   NOT NULL,
    rule_type       VARCHAR(16)   NOT NULL,
    severity        VARCHAR(8)    NOT NULL,
    threshold_value DECIMAL(20,2),
    threshold_text  VARCHAR(500),
    suggestion      VARCHAR(500),
    status          VARCHAR(16)   NOT NULL,
    description     VARCHAR(500),
    updated_by      VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_review_rule_code ON ai_review_rule (tenant_id, code);

CREATE TABLE ai_review_case (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    case_no           VARCHAR(40)   NOT NULL,
    doc_type          VARCHAR(16)   NOT NULL,
    doc_id            VARCHAR(40)   NOT NULL,
    doc_no            VARCHAR(40)   NOT NULL,
    title             VARCHAR(200),
    applicant_id      VARCHAR(64),
    applicant_name    VARCHAR(64),
    department        VARCHAR(64),
    amount            DECIMAL(20,2) NOT NULL,
    currency          VARCHAR(8),
    vendor_id         VARCHAR(40),
    vendor_name       VARCHAR(120),
    vendor_risk_level VARCHAR(16),
    attachment_count  INT           NOT NULL,
    tax_rate          DECIMAL(8,4),
    status            VARCHAR(16)   NOT NULL,
    risk_score        DECIMAL(6,2)  NOT NULL,
    risk_level        VARCHAR(8)    NOT NULL,
    model_code        VARCHAR(40)   NOT NULL,
    recommendation    VARCHAR(500),
    submitted_at      TIMESTAMP     NOT NULL,
    reviewed_at       TIMESTAMP,
    reviewer_id       VARCHAR(64),
    reviewer_name     VARCHAR(64),
    decision          VARCHAR(16),
    review_comment    VARCHAR(500),
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_review_case_no ON ai_review_case (tenant_id, case_no);
CREATE UNIQUE INDEX uk_ai_review_case_doc ON ai_review_case (tenant_id, doc_type, doc_id);
CREATE INDEX idx_ai_review_case_status ON ai_review_case (tenant_id, status, risk_level);

CREATE TABLE ai_review_finding (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    case_id       VARCHAR(40)   NOT NULL,
    rule_code     VARCHAR(40)   NOT NULL,
    finding_type  VARCHAR(16)   NOT NULL,
    severity      VARCHAR(8)    NOT NULL,
    message       VARCHAR(500)  NOT NULL,
    suggestion    VARCHAR(500),
    evidence_json VARCHAR(2000),
    source        VARCHAR(16)   NOT NULL,
    created_at    TIMESTAMP     NOT NULL
);

CREATE INDEX idx_ai_review_finding_case ON ai_review_finding (tenant_id, case_id);

-- ---------------------------------------------------------------- 智能问答

CREATE TABLE ai_assistant_catalog (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    code           VARCHAR(40)  NOT NULL,
    name           VARCHAR(160) NOT NULL,
    category       VARCHAR(24)  NOT NULL,
    source_type    VARCHAR(16)  NOT NULL,
    source_domain  VARCHAR(32)  NOT NULL,
    metric_code    VARCHAR(40),
    caliber        VARCHAR(500) NOT NULL,
    unit           VARCHAR(16),
    keywords       VARCHAR(500) NOT NULL,
    source_version INT          NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_ai_catalog_code ON ai_assistant_catalog (tenant_id, code);

CREATE TABLE ai_assistant_question (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    question_no   VARCHAR(40)  NOT NULL,
    question_text VARCHAR(500) NOT NULL,
    category      VARCHAR(24)  NOT NULL,
    intent        VARCHAR(24)  NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    asked_by      VARCHAR(64),
    asked_by_name VARCHAR(64),
    asked_at      TIMESTAMP    NOT NULL,
    created_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_ai_question_no ON ai_assistant_question (tenant_id, question_no);
CREATE INDEX idx_ai_question_asked ON ai_assistant_question (tenant_id, asked_at);

CREATE TABLE ai_assistant_answer (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    question_id   VARCHAR(40)   NOT NULL,
    answer_text   VARCHAR(2000) NOT NULL,
    confidence    DECIMAL(5,4)  NOT NULL,
    sources_json  VARCHAR(4000) NOT NULL,
    calibers_json VARCHAR(4000) NOT NULL,
    query_json    VARCHAR(2000),
    created_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_ai_answer_question ON ai_assistant_answer (tenant_id, question_id);

-- 数据域指标变更投影：只保存指标编码/版本引用，用于问答口径引用，不复制指标定义。
CREATE TABLE ai_metric_projection (
    event_id    VARCHAR(40) PRIMARY KEY,
    tenant_id   VARCHAR(32) NOT NULL,
    metric_id   VARCHAR(40) NOT NULL,
    metric_code VARCHAR(40) NOT NULL,
    version     INT         NOT NULL,
    occurred_at TIMESTAMP   NOT NULL,
    created_at  TIMESTAMP   NOT NULL
);

CREATE INDEX idx_ai_metric_projection ON ai_metric_projection (tenant_id, metric_code);
