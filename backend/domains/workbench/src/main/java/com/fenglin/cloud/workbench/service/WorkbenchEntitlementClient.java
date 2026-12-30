package com.fenglin.cloud.workbench.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 租户单元权益读取：应用中心按订阅单元过滤，启动时二次校验。
 * 控制面不可用时返回 empty，由调用方决定降级（网关已做 fail-closed）。
 */
@Component
public class WorkbenchEntitlementClient {

    private static final Logger log = LoggerFactory.getLogger(WorkbenchEntitlementClient.class);

    private final RestClient restClient;

    public WorkbenchEntitlementClient(
            @Value("${fl.workbench.tenant-base-url:http://localhost:8082}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofMillis(500).toMillis());
        factory.setReadTimeout((int) Duration.ofMillis(800).toMillis());
        String resolved = baseUrl == null || baseUrl.isBlank() ? "http://127.0.0.1:1" : baseUrl;
        this.restClient = RestClient.builder().baseUrl(resolved).requestFactory(factory).build();
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @SuppressWarnings("unchecked")
    public Optional<List<String>> units(String tenantId) {
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/api/internal/tenant/entitlements?tenantId={tenantId}", tenantId)
                    .retrieve().body(Map.class);
            Object data = body == null ? null : body.get("data");
            if (!(data instanceof Map<?, ?> map)) {
                return Optional.empty();
            }
            List<String> units = new ArrayList<>();
            Object raw = ((Map<String, Object>) map).get("units");
            if (raw instanceof List<?> list) {
                list.forEach(item -> units.add(String.valueOf(item)));
            }
            return Optional.of(units);
        } catch (RuntimeException ex) {
            log.warn("租户权益不可用，应用中心不做单元过滤 tenantId={}：{}", tenantId, ex.getMessage());
            return Optional.empty();
        }
    }
}
