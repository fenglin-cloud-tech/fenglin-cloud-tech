-- L1/L2 隔离：数据源路由与独立实例登记（设计 04 §5.1、§4.1）。
-- 说明：progress/JSON 字段统一用 VARCHAR 存储，保证 H2（MODE=PostgreSQL）与 PostgreSQL 同构；
-- PostgreSQL 生产可另行 ALTER 为 JSONB，不影响应用层读写。

CREATE TABLE tenant_db_route (
    route_id        VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    level           SMALLINT     NOT NULL,
    cluster_code    VARCHAR(32)  NOT NULL,
    database_name   VARCHAR(64)  NOT NULL,
    schema_name     VARCHAR(64),
    shard_key       INT          NOT NULL,
    dsn_secret_ref  VARCHAR(200) NOT NULL,
    max_pool_size   INT          NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    decision_reason VARCHAR(500),
    data_region     VARCHAR(16),
    version         INT          NOT NULL,
    updated_at      TIMESTAMP    NOT NULL,
    CONSTRAINT uk_tenant_db_route UNIQUE (tenant_id, database_name)
);

CREATE INDEX idx_tenant_db_route_level ON tenant_db_route (level, cluster_code, status);
CREATE INDEX idx_tenant_db_route_tenant ON tenant_db_route (tenant_id, status);

-- L2 独立实例档位：db-s 4C16G/500GB/200 连接、db-m 8C32G/2TB/400、db-l 16C64G/8TB/800。
CREATE TABLE tenant_db_instance (
    instance_code   VARCHAR(32)  PRIMARY KEY,
    cluster_code    VARCHAR(32)  NOT NULL,
    spec            VARCHAR(8)   NOT NULL,
    region          VARCHAR(16)  NOT NULL,
    max_connections INT          NOT NULL,
    max_storage_gb  INT          NOT NULL,
    dsn_secret_ref  VARCHAR(200) NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    created_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_tenant_db_instance_region ON tenant_db_instance (region, status);

INSERT INTO tenant_db_instance (instance_code, cluster_code, spec, region, max_connections,
                                max_storage_gb, dsn_secret_ref, status, created_at)
SELECT 'dbi_l2s_east', 'dedicated-east', 'db-s', 'cn-east-1', 200, 500,
       'secret://fl/l2/dedicated-east', 'ACTIVE', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM tenant_db_instance WHERE instance_code = 'dbi_l2s_east');

INSERT INTO tenant_db_instance (instance_code, cluster_code, spec, region, max_connections,
                                max_storage_gb, dsn_secret_ref, status, created_at)
SELECT 'dbi_l2m_east', 'dedicated-east-m', 'db-m', 'cn-east-1', 400, 2048,
       'secret://fl/l2/dedicated-east-m', 'ACTIVE', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM tenant_db_instance WHERE instance_code = 'dbi_l2m_east');
