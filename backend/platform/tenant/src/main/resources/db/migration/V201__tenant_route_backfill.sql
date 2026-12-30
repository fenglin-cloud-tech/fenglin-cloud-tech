-- 存量租户回填 L0 默认路由（设计 04 §12 V201，幂等）。
-- route_id 固定为 rte_l0_ + tenant_id（7 + 32 = 39 字符，满足 VARCHAR(40)）。
-- 分片键回填为 0，后续由路由服务按 hash(tenant_id) % 1024 计算覆盖。

INSERT INTO tenant_db_route (route_id, tenant_id, level, cluster_code, database_name,
                             schema_name, shard_key, dsn_secret_ref, max_pool_size, status,
                             decision_reason, data_region, version, updated_at)
SELECT 'rte_l0_' || t.tenant_id, t.tenant_id, 0, 'pg-cluster-a', 'fl_tenant',
       NULL, 0, '', 8, 'ACTIVE',
       '存量租户回填 L0 默认路由（V201）', 'cn-east-1', 1, CURRENT_TIMESTAMP
  FROM tenant t
 WHERE NOT EXISTS (
       SELECT 1 FROM tenant_db_route r
        WHERE r.tenant_id = t.tenant_id AND r.database_name = 'fl_tenant'
 );
