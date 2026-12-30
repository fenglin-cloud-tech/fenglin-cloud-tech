package com.fenglin.cloud.billing.service;

import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.billing.config.BillingProperties;

/**
 * IAM 席位用量客户端：billing 每日快照读取 activeSeats/limit/version；不可用时只告警，不阻断账单。
 */
@Component
public class IamSeatUsageClient {

    private static final Logger log = LoggerFactory.getLogger(IamSeatUsageClient.class);

    private final RestClient restClient;

    public IamSeatUsageClient(BillingProperties properties) {
        this.restClient = RestClient.builder()
                .baseUrl(properties.getIamUri())
                .build();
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
                    .retrieve()
                    .body(Map.class);
            if (body == null) {
                return Optional.empty();
            }
            Object data = body.get("data");
            if (!(data instanceof Map<?, ?> map)) {
                return Optional.empty();
            }
            Object active = ((Map<String, Object>) map).get("activeSeats");
            return active instanceof Number number ? Optional.of(number.intValue()) : Optional.empty();
        } catch (RuntimeException ex) {
            log.warn("IAM 席位用量不可用，跳过本次快照 tenantId={}：{}", tenantId, ex.getMessage());
            return Optional.empty();
        }
    }
}
