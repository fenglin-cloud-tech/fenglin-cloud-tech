package com.fenglin.cloud.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户权益快照客户端：读取 {@code /api/internal/tenant/entitlements} 并缓存。
 *
 * <p>缓存 TTL 默认 60s（设计 04 §2.3.3 的版本轮询由
 * {@code /api/internal/tenant/entitlement-version} 提供）。租户中台不可用时返回空，
 * 由过滤器 fail-open 放行且不注入 {@code X-FL-Units}，避免网关成为全局单点。</p>
 */
@Component
public class EntitlementClient {

    private static final Logger log = LoggerFactory.getLogger(EntitlementClient.class);

    private final WebClient webClient;
    private final ServiceTokenService serviceTokenService;
    private final long cacheTtlMillis;
    private final long timeoutMillis;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public EntitlementClient(EntitlementProperties properties,
                             ServiceTokenService serviceTokenService) {
        this.webClient = WebClient.builder().baseUrl(properties.getTenantUri()).build();
        this.serviceTokenService = serviceTokenService;
        this.cacheTtlMillis = Math.max(0, properties.getCacheTtlMs());
        this.timeoutMillis = Math.max(100, properties.getTimeoutMs());
    }

    public Mono<Snapshot> snapshot(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return Mono.empty();
        }
        long now = System.currentTimeMillis();
        Cached cached = cache.get(tenantId);
        if (cached != null && cached.expiresAt() > now) {
            return Mono.just(cached.snapshot());
        }
        return webClient.get()
                .uri(uri -> uri.path("/api/internal/tenant/entitlements")
                        .queryParam("tenantId", tenantId).build())
                .headers(headers -> {
                    headers.set("X-FL-User", "gateway");
                    headers.set("X-FL-User-Name", "gateway");
                    headers.set("X-FL-Tenant", tenantId);
                    String token = serviceTokenService.tokenOrNull();
                    if (token != null) {
                        headers.set(ServiceTokenService.HEADER, token);
                    }
                })
                .retrieve()
                .bodyToMono(JsonNode.class)
                .timeout(Duration.ofMillis(timeoutMillis))
                .map(body -> {
                    JsonNode data = body.path("data");
                    Set<String> units = new LinkedHashSet<>();
                    data.path("units").forEach(node -> units.add(node.asText()));
                    Snapshot snapshot = new Snapshot(data.path("version").asInt(0), units);
                    if (cacheTtlMillis > 0) {
                        cache.put(tenantId, new Cached(snapshot,
                                System.currentTimeMillis() + cacheTtlMillis));
                    }
                    return snapshot;
                })
                .onErrorResume(error -> {
                    log.warn("权益快照读取失败（本次不注入 X-FL-Units）：tenant={}，原因={}",
                            tenantId, error.getMessage());
                    return Mono.empty();
                });
    }

    public record Snapshot(int version, Set<String> units) {
    }

    private record Cached(Snapshot snapshot, long expiresAt) {
    }
}
