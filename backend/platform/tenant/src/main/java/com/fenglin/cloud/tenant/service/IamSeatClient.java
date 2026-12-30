package com.fenglin.cloud.tenant.service;

import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * IAM 席位用量读取：仅供权益快照展示 seatUsed；不可用时不阻断快照。
 */
@Component
public class IamSeatClient {

    private static final Logger log = LoggerFactory.getLogger(IamSeatClient.class);

    private final RestClient restClient;

    public IamSeatClient(@Value("${fl.iam.base-url:http://localhost:8081}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @SuppressWarnings("unchecked")
    public Optional<Integer> activeSeats(String tenantId) {
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/api/internal/iam/tenants/{tenantId}/seat-usage", tenantId)
                    .retrieve().body(Map.class);
            Object data = body == null ? null : body.get("data");
            if (data instanceof Map<?, ?> map) {
                Object active = ((Map<String, Object>) map).get("activeSeats");
                if (active instanceof Number number) {
                    return Optional.of(number.intValue());
                }
            }
            return Optional.empty();
        } catch (RuntimeException ex) {
            log.warn("IAM 席位用量不可用 tenantId={}：{}", tenantId, ex.getMessage());
            return Optional.empty();
        }
    }
}
