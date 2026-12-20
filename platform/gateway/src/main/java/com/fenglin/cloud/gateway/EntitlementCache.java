package com.fenglin.cloud.gateway;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户权益快照缓存：TTL 60s；刷新失败时允许 5 分钟内的旧快照并标记 stale，超过则 fail-closed。
 */
@Component
public class EntitlementCache {

    public record CacheEntry(List<String> units, int version, Instant fetchedAt, boolean stale) {
        long ageMillis() {
            return Duration.between(fetchedAt, Instant.now()).toMillis();
        }
    }

    private final EntitlementProperties properties;
    private final WebClient webClient;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public EntitlementCache(EntitlementProperties properties) {
        this.properties = properties;
        this.webClient = WebClient.builder().baseUrl(properties.getTenantUri()).build();
    }

    public Mono<CacheEntry> load(String tenantId) {
        CacheEntry cached = cache.get(tenantId);
        if (cached != null && Duration.between(cached.fetchedAt(), Instant.now()).toMillis()
                < properties.getCacheTtlMs()) {
            return Mono.just(cached);
        }
        return fetch(tenantId)
                .map(entry -> {
                    cache.put(tenantId, entry);
                    return entry;
                })
                .onErrorResume(ex -> {
                    CacheEntry old = cache.get(tenantId);
                    if (old != null && old.ageMillis() <= properties.getMaxStaleMs()) {
                        return Mono.just(new CacheEntry(old.units(), old.version(), old.fetchedAt(), true));
                    }
                    return Mono.empty();
                });
    }

    @SuppressWarnings("unchecked")
    private Mono<CacheEntry> fetch(String tenantId) {
        return webClient.get()
                .uri("/api/internal/tenant/entitlements?tenantId={tenantId}", tenantId)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofMillis(properties.getTimeoutMs()))
                .map(body -> {
                    Object data = body.get("data");
                    if (!(data instanceof Map<?, ?> map)) {
                        throw new IllegalStateException("权益快照缺少 data");
                    }
                    Map<String, Object> raw = (Map<String, Object>) map;
                    List<String> units = new ArrayList<>();
                    if (raw.get("units") instanceof List<?> list) {
                        list.forEach(item -> units.add(String.valueOf(item)));
                    }
                    int version = raw.get("version") instanceof Number number ? number.intValue() : 0;
                    return new CacheEntry(units, version, Instant.now(), false);
                });
    }

    /** 测试与运维：主动失效。 */
    public void invalidate(String tenantId) {
        if (tenantId == null) {
            cache.clear();
        } else {
            cache.remove(tenantId);
        }
    }

    public Map<String, Object> metrics() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("cachedTenants", cache.size());
        return data;
    }
}
