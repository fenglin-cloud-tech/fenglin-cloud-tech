-- 丰麟云协同·协同办公（FL-OAC-01）P0：公告（分类/已读回执/附件元数据）、
-- 文档与知识库（文件夹/文档/版本/可见性）、会议（会议室/预约/参会人/纪要）、
-- 个人与团队日程、个人与团队任务及评论。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V100__oac_rls.sql 启用行级安全。

CREATE TABLE oac_announcement_category (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    sort_order  INT          NOT NULL,
    created_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_ann_category_code
    ON oac_announcement_category (tenant_id, code);

CREATE TABLE oac_announcement (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    category_id    VARCHAR(40)   NOT NULL,
    title          VARCHAR(200)  NOT NULL,
    summary        VARCHAR(500),
    content        VARCHAR(8000) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    pinned         BOOLEAN       NOT NULL,
    publisher_id   VARCHAR(32),
    publisher_name VARCHAR(64),
    published_at   TIMESTAMP,
    withdrawn_at   TIMESTAMP,
    view_count     INT           NOT NULL,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE INDEX idx_oac_ann_tenant_time
    ON oac_announcement (tenant_id, status, pinned, published_at);
CREATE INDEX idx_oac_ann_category
    ON oac_announcement (tenant_id, category_id);

CREATE TABLE oac_announcement_read (
    tenant_id       VARCHAR(32) NOT NULL,
    announcement_id VARCHAR(40) NOT NULL,
    user_id         VARCHAR(32) NOT NULL,
    user_name       VARCHAR(64),
    read_at         TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, announcement_id, user_id)
);

CREATE INDEX idx_oac_ann_read_user ON oac_announcement_read (tenant_id, user_id, read_at);

CREATE TABLE oac_attachment (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    biz_type     VARCHAR(24)  NOT NULL,
    biz_id       VARCHAR(40)  NOT NULL,
    file_name    VARCHAR(200) NOT NULL,
    file_url     VARCHAR(500) NOT NULL,
    file_size    BIGINT       NOT NULL,
    content_type VARCHAR(100),
    uploaded_by  VARCHAR(32),
    uploaded_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_oac_attachment_biz ON oac_attachment (tenant_id, biz_type, biz_id);

CREATE TABLE oac_document_folder (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    parent_id  VARCHAR(40),
    name       VARCHAR(128) NOT NULL,
    path       VARCHAR(500) NOT NULL,
    sort_order INT          NOT NULL,
    created_by VARCHAR(32),
    created_at TIMESTAMP    NOT NULL
);

CREATE INDEX idx_oac_folder_parent ON oac_document_folder (tenant_id, parent_id, sort_order);

CREATE TABLE oac_document (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    folder_id       VARCHAR(40),
    title           VARCHAR(200) NOT NULL,
    summary         VARCHAR(500),
    visibility      VARCHAR(16)  NOT NULL,
    department_id   VARCHAR(32),
    owner_id        VARCHAR(32)  NOT NULL,
    owner_name      VARCHAR(64),
    current_version INT          NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_oac_document_folder ON oac_document (tenant_id, folder_id, status);
CREATE INDEX idx_oac_document_visibility ON oac_document (tenant_id, visibility, owner_id);

CREATE TABLE oac_document_version (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    document_id     VARCHAR(40)   NOT NULL,
    version_no      INT           NOT NULL,
    content         VARCHAR(8000) NOT NULL,
    change_note     VARCHAR(500),
    created_by      VARCHAR(32),
    created_by_name VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_document_version
    ON oac_document_version (tenant_id, document_id, version_no);

CREATE TABLE oac_meeting_room (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    location   VARCHAR(200),
    capacity   INT          NOT NULL,
    equipment  VARCHAR(200),
    status     VARCHAR(16)  NOT NULL,
    created_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_room_code ON oac_meeting_room (tenant_id, code);

CREATE TABLE oac_meeting (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    title            VARCHAR(200) NOT NULL,
    room_id          VARCHAR(40)  NOT NULL,
    room_name        VARCHAR(128) NOT NULL,
    organizer_id     VARCHAR(32)  NOT NULL,
    organizer_name   VARCHAR(64),
    start_time       TIMESTAMP    NOT NULL,
    end_time         TIMESTAMP    NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    agenda           VARCHAR(2000),
    reminder_minutes INT          NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE INDEX idx_oac_meeting_room_time
    ON oac_meeting (tenant_id, room_id, start_time, end_time);

CREATE TABLE oac_meeting_participant (
    tenant_id         VARCHAR(32) NOT NULL,
    meeting_id        VARCHAR(40) NOT NULL,
    user_id           VARCHAR(32) NOT NULL,
    user_name         VARCHAR(64),
    role              VARCHAR(16) NOT NULL,
    attendance_status VARCHAR(16) NOT NULL,
    PRIMARY KEY (tenant_id, meeting_id, user_id)
);

CREATE TABLE oac_meeting_minutes (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    meeting_id    VARCHAR(40)   NOT NULL,
    content       VARCHAR(8000) NOT NULL,
    recorder_id   VARCHAR(32),
    recorder_name VARCHAR(64),
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_minutes_meeting ON oac_meeting_minutes (tenant_id, meeting_id);

CREATE TABLE oac_schedule (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    title         VARCHAR(200) NOT NULL,
    schedule_type VARCHAR(16)  NOT NULL,
    owner_id      VARCHAR(32)  NOT NULL,
    owner_name    VARCHAR(64),
    department_id VARCHAR(32),
    start_time    TIMESTAMP    NOT NULL,
    end_time      TIMESTAMP    NOT NULL,
    location      VARCHAR(200),
    description   VARCHAR(1000),
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE INDEX idx_oac_schedule_owner_time
    ON oac_schedule (tenant_id, schedule_type, owner_id, start_time);

CREATE TABLE oac_task (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    title         VARCHAR(200)  NOT NULL,
    description   VARCHAR(2000),
    task_type     VARCHAR(16)   NOT NULL,
    creator_id    VARCHAR(32)   NOT NULL,
    creator_name  VARCHAR(64),
    assignee_id   VARCHAR(32)   NOT NULL,
    assignee_name VARCHAR(64),
    department_id VARCHAR(32),
    priority      VARCHAR(16)   NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    due_date      DATE,
    completed_at  TIMESTAMP,
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE INDEX idx_oac_task_assignee
    ON oac_task (tenant_id, assignee_id, status, due_date);
CREATE INDEX idx_oac_task_type ON oac_task (tenant_id, task_type, status);

CREATE TABLE oac_task_comment (
    id          VARCHAR(40)   PRIMARY KEY,
    tenant_id   VARCHAR(32)   NOT NULL,
    task_id     VARCHAR(40)   NOT NULL,
    author_id   VARCHAR(32)   NOT NULL,
    author_name VARCHAR(64),
    content     VARCHAR(1000) NOT NULL,
    created_at  TIMESTAMP     NOT NULL
);

CREATE INDEX idx_oac_task_comment ON oac_task_comment (tenant_id, task_id, created_at);
