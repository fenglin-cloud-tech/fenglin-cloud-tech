-- 消息中心（设计 03 §8）：按用户维度已读、模板、偏好、外发回执与去重键。
-- 现有 wb_message.is_read 保留为「租户级默认已读」，用户维度以 wb_message_recipient.read_at 为准。
-- 回滚说明：可逆（DROP TABLE/INDEX/COLUMN），生产仅前滚。

ALTER TABLE wb_message ADD COLUMN template_code VARCHAR(64);
ALTER TABLE wb_message ADD COLUMN dedupe_key VARCHAR(128);
ALTER TABLE wb_message ADD COLUMN expire_at TIMESTAMP;
ALTER TABLE wb_message ADD COLUMN payload_json VARCHAR(4000);
ALTER TABLE wb_message ADD COLUMN sender VARCHAR(64);
-- 契约正文上限 5000 字符，历史列为 2000，放宽以匹配新契约
ALTER TABLE wb_message ALTER COLUMN body VARCHAR(5000);

CREATE UNIQUE INDEX uk_wb_message_dedupe ON wb_message (tenant_id, dedupe_key);
CREATE INDEX idx_wb_message_expire ON wb_message (tenant_id, expire_at);

CREATE TABLE wb_message_recipient (
    id             VARCHAR(64)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    message_id     VARCHAR(64)  NOT NULL,
    user_id        VARCHAR(64)  NOT NULL,
    read_at        TIMESTAMP,
    archived_at    TIMESTAMP,
    channels_json  VARCHAR(1000),
    delivered_json VARCHAR(1000),
    created_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_wb_message_recipient ON wb_message_recipient
    (tenant_id, message_id, user_id);
CREATE INDEX idx_wb_message_recipient_user ON wb_message_recipient
    (tenant_id, user_id, read_at, archived_at);

CREATE TABLE wb_message_template (
    template_code VARCHAR(64)  PRIMARY KEY,
    category      VARCHAR(16)  NOT NULL,
    title_tpl     VARCHAR(200) NOT NULL,
    body_tpl      VARCHAR(2000) NOT NULL,
    channels      VARCHAR(200) NOT NULL,
    level         VARCHAR(16)  NOT NULL,
    variables     VARCHAR(500) NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE TABLE wb_message_preference (
    tenant_id  VARCHAR(32)  NOT NULL,
    user_id    VARCHAR(64)  NOT NULL,
    prefs_json VARCHAR(4000) NOT NULL,
    updated_at TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, user_id)
);

CREATE TABLE wb_message_receipt (
    id              VARCHAR(64)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    message_id      VARCHAR(64)  NOT NULL,
    user_id         VARCHAR(64),
    channel         VARCHAR(16)  NOT NULL,
    provider_msg_id VARCHAR(128),
    status          VARCHAR(16)  NOT NULL,
    error           VARCHAR(500),
    attempts        INT          NOT NULL,
    next_retry_at   TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_wb_message_receipt_message ON wb_message_receipt (tenant_id, message_id);
CREATE INDEX idx_wb_message_receipt_retry ON wb_message_receipt (status, next_retry_at);

INSERT INTO wb_message_template (template_code, category, title_tpl, body_tpl, channels,
                                 level, variables, updated_at) VALUES
 ('TODO_APPROVAL', 'APPROVAL', '待办「${todoTitle}」待处理',
  '${applicant} 提交的${businessType}等待处理，请及时办理。', 'INBOX,IM', 'INFO',
  'todoTitle,applicant,businessType', TIMESTAMP '2026-12-01 00:00:00'),
 ('TODO_RESULT', 'APPROVAL', '待办「${todoTitle}」已${result}',
  '您处理的待办「${todoTitle}」已${result}，处理人：${operator}。', 'INBOX', 'INFO',
  'todoTitle,result,operator', TIMESTAMP '2026-12-01 00:00:00'),
 ('SYSTEM_NOTICE', 'SYSTEM', '${title}', '${body}', 'INBOX,EMAIL', 'INFO', 'title,body',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('ALERT_OVERDUE', 'ALERT', '待办逾期提醒：${todoTitle}',
  '待办「${todoTitle}」已逾期 ${overdueMinutes} 分钟，请尽快处理。', 'INBOX,EMAIL,SMS', 'ERROR',
  'todoTitle,overdueMinutes', TIMESTAMP '2026-12-01 00:00:00'),
 ('BUSINESS_UPDATE', 'BUSINESS', '${title}', '${body}', 'INBOX,IM', 'INFO', 'title,body',
  TIMESTAMP '2026-12-01 00:00:00'),
 ('MARKETING_PROMO', 'MARKETING', '${title}', '${body}', 'INBOX', 'INFO', 'title,body',
  TIMESTAMP '2026-12-01 00:00:00');
