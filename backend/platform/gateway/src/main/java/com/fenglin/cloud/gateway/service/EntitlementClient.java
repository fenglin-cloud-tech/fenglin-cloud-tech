package com.fenglin.cloud.gateway.service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.gateway.config.EntitlementProperties;

/**
 * 租户权益快照客户端：读取 {@code /api/internal/tenant/entitlements}。
 *
 * <p>只负责拉取，缓存与陈旧窗口由 {@link EntitlementCache} 负责。读取失败返回空，
 * 由缓存层决定回退到 5 分钟内的旧快照（标记 stale）或 fail-closed（503 FL120701）。</p>
 */
@Component
public class EntitlementClient {

    private static final Logger log = LoggerFactory.getLogger(EntitlementClient.class);

    private final WebClient webClient;
    private final ServiceTokenService serviceTokenService;
    private final long timeoutMillis;

    public EntitlementClient(EntitlementProperties properties,
                             ServiceTokenService serviceTokenService) {
        this.webClient = WebClient.builder().baseUrl(properties.getTenantUri()).build();
        this.serviceTokenService = serviceTokenService;
        this.timeoutMillis = Math.max(100, properties.getTimeoutMs());
    }

    /**
     * 拉取相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public Mono<Snapshot> fetch(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return Mono.empty();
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
                    Map<String, String> quotas = new LinkedHashMap<>();
                    data.path("quotas").fields().forEachRemaining(entry ->
                            quotas.put(entry.getKey(), entry.getValue().asText()));
                    return new Snapshot(data.path("version").asInt(0), units, quotas);
                })
                .onErrorResume(error -> {
                    log.warn("权益快照读取失败：tenant={}，原因={}", tenantId, error.getMessage());
                    return Mono.empty();
                });
    }

    /**
     * 网关记录，作为网关域内部传递的数据载体。
     */
    public record Snapshot(int version, Set<String> units, Map<String, String> quotas) {
    }
}
