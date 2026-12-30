package com.fenglin.cloud.gateway.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import com.fenglin.cloud.gateway.config.EntitlementProperties;

/**
 * 租户权益快照缓存：TTL 默认 60s；刷新失败时允许 5 分钟内的旧快照并标记 stale，
 * 超过窗口返回空，由过滤器 fail-closed（503 FL120701）。
 *
 * <p>数据来源为 {@link EntitlementClient}（带服务令牌），计费的缓存语义与 P5 的
 * 服务凭据读取在此合并，避免两套缓存并存。</p>
 */
@Component
public class EntitlementCache {

    /**
     * 缓存记录，作为网关域内部传递的数据载体。
     */
    public record CacheEntry(List<String> units, int version, Instant fetchedAt, boolean stale,
                             Map<String, String> quotas) {
        long ageMillis() {
            return Duration.between(fetchedAt, Instant.now()).toMillis();
        }
    }

    private final EntitlementProperties properties;
    private final EntitlementClient client;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public EntitlementCache(EntitlementProperties properties, EntitlementClient client) {
        this.properties = properties;
        this.client = client;
    }

    /**
     * 载入相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Mono<CacheEntry> load(String tenantId) {
        CacheEntry cached = cache.get(tenantId);
        if (cached != null && cached.ageMillis() < properties.getCacheTtlMs()) {
            return Mono.just(cached);
        }
        return client.fetch(tenantId)
                .map(snapshot -> {
                    CacheEntry entry = new CacheEntry(List.copyOf(snapshot.units()),
                            snapshot.version(), Instant.now(), false,
                            Map.copyOf(snapshot.quotas()));
                    cache.put(tenantId, entry);
                    return entry;
                })
                .switchIfEmpty(Mono.defer(() -> Mono.justOrEmpty(staleOf(tenantId))))
                .onErrorResume(error -> Mono.justOrEmpty(staleOf(tenantId)));
    }

    private CacheEntry staleOf(String tenantId) {
        CacheEntry old = cache.get(tenantId);
        if (old != null && old.ageMillis() <= properties.getMaxStaleMs()) {
            return new CacheEntry(old.units(), old.version(), old.fetchedAt(), true,
                    old.quotas());
        }
        return null;
    }

    /** 测试与运维：主动失效。 */
    public void invalidate(String tenantId) {
        if (tenantId == null) {
            cache.clear();
        } else {
            cache.remove(tenantId);
        }
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public Map<String, Object> metrics() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("cachedTenants", cache.size());
        return data;
    }
}
