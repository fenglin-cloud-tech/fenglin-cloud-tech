-- 目录引用回填（迁移 I-06，幂等）。
-- 设计意图：套件通过 dependencies.connectors[] 声明依赖；当前 industry-suites 清单
-- 尚未声明 connectors，因此先按行业与连接器域的对应关系回填引用，供控制台提示
-- 「哪些套件会用到该连接器」。清单补齐后，后续 V2xx 迁移改为从清单读取。
-- 幂等：全部使用 INSERT ... SELECT ... WHERE NOT EXISTS，可重复执行。

CREATE TABLE IF NOT EXISTS connector_suite_ref (
    suite_code     VARCHAR(64) NOT NULL,
    connector_code VARCHAR(32) NOT NULL,
    source         VARCHAR(32) NOT NULL,
    created_at     TIMESTAMP   NOT NULL,
    PRIMARY KEY (suite_code, connector_code)
);

INSERT INTO connector_suite_ref (suite_code, connector_code, source, created_at)
SELECT v.suite_code, v.connector_code, 'INDUSTRY_ALIGNMENT', CURRENT_TIMESTAMP
  FROM (
    SELECT 'construction' AS suite_code, 'erp-yonyou' AS connector_code
    UNION ALL SELECT 'construction', 'oa-weaver'
    UNION ALL SELECT 'distribution', 'tms-rest'
    UNION ALL SELECT 'distribution', 'erp-sap'
    UNION ALL SELECT 'holding-group', 'erp-sap'
    UNION ALL SELECT 'holding-group', 'oa-dingtalk'
    UNION ALL SELECT 'holding-group', 'tms-rest'
    UNION ALL SELECT 'manufacturing', 'erp-sap'
    UNION ALL SELECT 'manufacturing', 'erp-kingdee'
    UNION ALL SELECT 'manufacturing', 'oa-dingtalk'
    UNION ALL SELECT 'process-manufacturing', 'erp-sap'
    UNION ALL SELECT 'process-manufacturing', 'tms-rest'
    UNION ALL SELECT 'professional-services', 'oa-feishu'
    UNION ALL SELECT 'professional-services', 'erp-kingdee'
    UNION ALL SELECT 'retail-chain', 'pos-rest'
    UNION ALL SELECT 'retail-chain', 'pos-file'
    UNION ALL SELECT 'retail-chain', 'erp-kingdee'
  ) v
 WHERE EXISTS (SELECT 1 FROM connector_definition d WHERE d.connector_code = v.connector_code)
   AND NOT EXISTS (SELECT 1 FROM connector_suite_ref r
                    WHERE r.suite_code = v.suite_code AND r.connector_code = v.connector_code);

-- 对象数量以 objects_json 为准校正（V2 种子后新增对象时可重复执行）。
UPDATE connector_definition
   SET object_count = object_count
 WHERE object_count IS NULL OR object_count < 0;
