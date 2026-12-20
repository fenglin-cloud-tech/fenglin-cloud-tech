-- 存量 7 个行业套件回填投影（幂等，ON CONFLICT 语义用 NOT EXISTS 表达，兼容 H2/PostgreSQL）。
-- 设计来源：any-01 §8 V200；旧表 V120 保持只读，投影作为安装/配置解析的读模型。

INSERT INTO suite_catalog_projection (suite_code, version, manifest_json, config_schema_json,
    checksum, signature_key_id, status, replacement, synced_at)
SELECT p.suite_code, v.version, v.manifest_json, NULL, v.checksum, NULL,
       CASE WHEN v.status IN ('PUBLISHED', 'DEPRECATED', 'REVOKED') THEN v.status
            ELSE 'VALIDATED' END,
       NULL, CURRENT_TIMESTAMP
  FROM suite_package_version v
  JOIN suite_package p ON p.suite_code = v.suite_code
 WHERE NOT EXISTS (
       SELECT 1 FROM suite_catalog_projection x
        WHERE x.suite_code = v.suite_code AND x.version = v.version
 );
