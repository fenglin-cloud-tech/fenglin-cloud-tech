package com.fenglin.cloud.rls.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import com.fenglin.cloud.rls.dto.TenantRoute;

/**
 * 路由本地缓存（Caffeine 等价实现）：TTL 60s、容量上限、版本比对。
 *
 * <p>生产环境在本地缓存前还有 Redis 二级缓存；本类保持无第三方依赖，
 * 便于私有化环境与单元测试使用。缓存命中不阻塞请求；未命中时回源
 * {@link TenantRouteProvider}。</p>
 */
public class TenantRouteCache {

    private final TenantRouteProvider provider;
    private final Duration ttl;
    private final int maxEntries;
    private final Clock clock;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public TenantRouteCache(TenantRouteProvider provider, Duration ttl, int maxEntries) {
        this(provider, ttl, maxEntries, Clock.systemUTC());
    }

    public TenantRouteCache(TenantRouteProvider provider, Duration ttl, int maxEntries,
                            Clock clock) {
        this.provider = provider;
        this.ttl = ttl;
        this.maxEntries = Math.max(1, maxEntries);
        this.clock = clock;
    }

    /**
     * 解析相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public TenantRoute resolve(String tenantId) {
        return resolve(tenantId, null);
    }

    /**
     * 版本比对：请求携带的 routeVersion 与缓存不一致时强制回源，避免切流后短暂串租户。
     */
    public TenantRoute resolve(String tenantId, Integer expectedVersion) {
        if (tenantId == null || tenantId.isBlank()) {
            return null;
        }
        Instant now = Instant.now(clock);
        Entry entry = entries.get(tenantId);
        if (entry != null && entry.expiresAt().isAfter(now)) {
            if (expectedVersion == null || entry.route() == null
                    || entry.route().version() == expectedVersion) {
                hits.incrementAndGet();
                return entry.route();
            }
        }
        misses.incrementAndGet();
        TenantRoute route;
        try {
            route = provider.resolve(tenantId);
        } catch (RuntimeException ex) {
            // 回源失败时保留旧值（若有），避免控制面抖动放大为数据面故障。
            if (entry != null) {
                return entry.route();
            }
            throw ex;
        }
        if (entries.size() >= maxEntries) {
            entries.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
        }
        entries.put(tenantId, new Entry(route, now.plus(ttl)));
        return route;
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     */
    public void invalidate(String tenantId) {
        if (tenantId != null) {
            entries.remove(tenantId);
        }
    }

    /**
     * 处理相关数据。
     */
    public void invalidateAll() {
        entries.clear();
    }

    public long hitCount() {
        return hits.get();
    }

    public long missCount() {
        return misses.get();
    }

    public int size() {
        return entries.size();
    }

    private record Entry(TenantRoute route, Instant expiresAt) {
    }
}
