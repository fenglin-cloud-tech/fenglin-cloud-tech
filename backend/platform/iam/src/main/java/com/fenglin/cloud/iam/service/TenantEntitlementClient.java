package com.fenglin.cloud.iam.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 租户权益快照客户端（GET /api/internal/tenant/entitlements）。
 * 控制面不可用时返回 empty，由调用方决定回退/放行策略。
 */
@Component
public class TenantEntitlementClient {

    /**
     * 身份与权限记录，作为身份与权限域内部传递的数据载体。
     */
    public record Snapshot(String tenantId, String tenantStatus, String planCode,
                           String subscriptionStatus, int seatQuota, int version,
                           List<String> units, Map<String, Boolean> features) {
    }

    private final RestClient restClient;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    private record Cached(Snapshot snapshot, long fetchedAt) {
    }

    public TenantEntitlementClient(@Value("${fl.tenant.base-url:http://localhost:8082}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofMillis(500).toMillis());
        factory.setReadTimeout((int) Duration.ofMillis(800).toMillis());
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @SuppressWarnings("unchecked")
    public Optional<Snapshot> snapshot(String tenantId) {
        Cached cached = cache.get(tenantId);
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt() < 60_000) {
            return Optional.of(cached.snapshot());
        }
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/api/internal/tenant/entitlements?tenantId={tenantId}", tenantId)
                    .retrieve().body(Map.class);
            Object data = body == null ? null : body.get("data");
            if (!(data instanceof Map<?, ?> map)) {
                return Optional.empty();
            }
            Map<String, Object> raw = (Map<String, Object>) map;
            List<String> units = new ArrayList<>();
            if (raw.get("units") instanceof List<?> list) {
                list.forEach(item -> units.add(String.valueOf(item)));
            }
            Map<String, Boolean> features = new LinkedHashMap<>();
            if (raw.get("features") instanceof Map<?, ?> featureMap) {
                featureMap.forEach((key, value) ->
                        features.put(String.valueOf(key), Boolean.parseBoolean(String.valueOf(value))));
            }
            Snapshot snapshot = new Snapshot(tenantId, string(raw.get("tenantStatus")),
                    string(raw.get("planCode")), string(raw.get("subscriptionStatus")),
                    number(raw.get("seatQuota")), number(raw.get("version")), units, features);
            cache.put(tenantId, new Cached(snapshot, System.currentTimeMillis()));
            return Optional.of(snapshot);
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    private static String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static int number(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }
}
