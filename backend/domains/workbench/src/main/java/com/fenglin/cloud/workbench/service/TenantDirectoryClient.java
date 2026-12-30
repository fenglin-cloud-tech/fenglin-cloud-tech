package com.fenglin.cloud.workbench.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 租户名称查询：工作台只保存租户 ID，页面展示所需名称从租户中台读取并做短时缓存。
 * 租户中台不可用时降级为租户 ID，不阻断工作台首页加载。
 */
@Component
public class TenantDirectoryClient {

    private static final Logger log = LoggerFactory.getLogger(TenantDirectoryClient.class);
    private static final long CACHE_TTL_MILLIS = 60_000;

    private final RestClient restClient;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public TenantDirectoryClient(
            @Value("${fl.workbench.tenant-base-url:}") String baseUrl,
            @Value("${fl.workbench.tenant-lookup-timeout-ms:800}") long timeoutMillis,
            ServiceTokenService serviceTokenService) {
        if (baseUrl == null || baseUrl.isBlank()) {
            this.restClient = null;
        } else {
            Duration timeout = Duration.ofMillis(Math.max(100, timeoutMillis));
            HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(timeout);
            this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                    .requestInterceptor(new com.fenglin.cloud.common.serviceauth
                            .ServiceAuthInterceptor(serviceTokenService))
                    .build();
        }
    }

    /**
     * 处理租户，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 租户
     */
    public String tenantName(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return "";
        }
        if (restClient == null) {
            return tenantId;
        }
        CacheEntry cached = cache.get(tenantId);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAt() > now) {
            return cached.name();
        }
        String name = lookup(tenantId);
        cache.put(tenantId, new CacheEntry(name, now + CACHE_TTL_MILLIS));
        return name;
    }

    private String lookup(String tenantId) {
        try {
            JsonNode body = restClient.get()
                    .uri("/api/tenants/current")
                    .header("X-FL-User", TenantContext.userId() == null ? "system" : TenantContext.userId())
                    .header("X-FL-User-Name", "workbench")
                    .header("X-FL-Tenant", tenantId)
                    .header("X-FL-Perms", String.join(",", TenantContext.permissions()))
                    .retrieve()
                    .body(JsonNode.class);
            String name = body == null ? null : body.path("data").path("tenantName").asText(null);
            return name == null || name.isBlank() ? tenantId : name;
        } catch (RuntimeException ex) {
            log.debug("租户名称查询失败，降级为租户 ID：tenant={}, error={}", tenantId, ex);
            return tenantId;
        }
    }

    private record CacheEntry(String name, long expiresAt) {
    }
}
