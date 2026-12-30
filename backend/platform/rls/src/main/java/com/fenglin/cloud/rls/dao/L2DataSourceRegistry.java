package com.fenglin.cloud.rls.dao;

import java.sql.SQLException;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fenglin.cloud.rls.config.TenantRoutingProperties;
import com.fenglin.cloud.rls.dto.TenantRoute;
import com.fenglin.cloud.rls.service.SecretResolver;

/**
 * L2 独立实例数据源缓存：按 {@code dsnSecretRef} 复用 Hikari 池。
 *
 * <p>约束（设计 04 §8.1）：每服务最多 50 个实例池、空闲 30 分钟关闭、
 * DSN 只通过 {@link SecretResolver} 解析，不落库不明文返回。</p>
 */
public class L2DataSourceRegistry implements TenantDataSourceRegistry, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(L2DataSourceRegistry.class);

    private final SecretResolver secretResolver;
    private final TenantRoutingProperties properties;
    private final Map<String, PoolEntry> pools = new LinkedHashMap<>(16, 0.75f, true);

    public L2DataSourceRegistry(SecretResolver secretResolver, TenantRoutingProperties properties) {
        this.secretResolver = secretResolver;
        this.properties = properties;
    }

    @Override
    public synchronized DataSource resolve(TenantRoute route) throws SQLException {
        evictIdle();
        String key = key(route);
        PoolEntry existing = pools.get(key);
        if (existing != null) {
            existing.touch();
            return existing.dataSource();
        }
        if (pools.size() >= properties.getL2MaxPools()) {
            evictLeastRecentlyUsed();
        }
        String dsn = secretResolver.resolve(route.dsnSecretRef());
        if (dsn == null || dsn.isBlank()) {
            throw new SQLException("L2 实例 DSN 不可用：" + route.clusterCode(), "FL104");
        }
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setPoolName("fl-l2-" + route.clusterCode());
        dataSource.setJdbcUrl(dsn);
        dataSource.setMaximumPoolSize(Math.min(
                route.maxPoolSize() > 0 ? route.maxPoolSize() : properties.getL2PoolMaxSize(),
                properties.getL2PoolMaxSize()));
        dataSource.setMinimumIdle(1);
        dataSource.setConnectionTimeout(2000);
        dataSource.setIdleTimeout(properties.getL2IdleTimeout().toMillis());
        dataSource.setMaxLifetime(1_800_000);
        dataSource.setLeakDetectionThreshold(10_000);
        PoolEntry entry = new PoolEntry(dataSource, Instant.now());
        pools.put(key, entry);
        log.info("L2 独立实例池已创建：cluster={} maxPool={}", route.clusterCode(),
                dataSource.getMaximumPoolSize());
        return dataSource;
    }

    private void evictIdle() {
        Instant threshold = Instant.now().minus(properties.getL2IdleTimeout());
        Iterator<Map.Entry<String, PoolEntry>> iterator = pools.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, PoolEntry> entry = iterator.next();
            if (entry.getValue().lastAccess().isBefore(threshold)) {
                entry.getValue().dataSource().close();
                iterator.remove();
                log.info("L2 空闲实例池已释放：{}", entry.getKey());
            }
        }
    }

    private void evictLeastRecentlyUsed() {
        Iterator<Map.Entry<String, PoolEntry>> iterator = pools.entrySet().iterator();
        if (iterator.hasNext()) {
            Map.Entry<String, PoolEntry> eldest = iterator.next();
            eldest.getValue().dataSource().close();
            iterator.remove();
            log.warn("L2 实例池达到上限，释放最久未用：{}", eldest.getKey());
        }
    }

    private static String key(TenantRoute route) {
        return route.clusterCode() + "|" + route.dsnSecretRef();
    }

    public synchronized int poolCount() {
        return pools.size();
    }

    @Override
    public synchronized void close() {
        pools.values().forEach(entry -> entry.dataSource().close());
        pools.clear();
    }

    private static final class PoolEntry {
        private final HikariDataSource dataSource;
        private volatile Instant lastAccess;

        private PoolEntry(HikariDataSource dataSource, Instant lastAccess) {
            this.dataSource = dataSource;
            this.lastAccess = lastAccess;
        }

        private HikariDataSource dataSource() {
            return dataSource;
        }

        private Instant lastAccess() {
            return lastAccess;
        }

        private void touch() {
            lastAccess = Instant.now();
        }
    }
}
