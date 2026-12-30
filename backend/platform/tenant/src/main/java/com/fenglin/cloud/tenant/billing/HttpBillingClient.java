package com.fenglin.cloud.tenant.billing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 计费服务 HTTP 客户端：服务间调用失败时透传上游错误码，计费不可用返回 FL120701。
 */
@Component
public class HttpBillingClient implements BillingClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public HttpBillingClient(@Value("${fl.billing.base-url:http://localhost:8100}") String baseUrl,
                             ObjectMapper objectMapper) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    @Override
    public SubscriptionSnapshot createSubscription(CreateSubscriptionRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", request.tenantId());
        body.put("planCode", request.planCode());
        body.put("planVersion", request.planVersion());
        body.put("trialDays", request.trialDays());
        body.put("seats", request.seats());
        body.put("suites", request.suites());
        body.put("requiredUnits", request.requiredUnits());
        body.put("source", request.source());
        body.put("idempotencyKey", request.idempotencyKey());
        Map<String, Object> data = data(post("/api/internal/billing/subscriptions", body,
                request.idempotencyKey()));
        SubscriptionSnapshot snapshot = toSnapshot(data);
        // 创建响应只返回订阅视图，再取一次快照以拿到完整权益与周期
        return snapshot.subscriptionId() == null ? snapshot : snapshot(request.tenantId());
    }

    @Override
    public SubscriptionSnapshot snapshot(String tenantId) {
        return toSnapshot(data(get("/api/internal/billing/tenants/" + tenantId + "/subscription")));
    }

    @Override
    public Map<String, String> quotas(String tenantId) {
        Map<String, Object> data = data(get("/api/internal/billing/tenants/" + tenantId + "/quotas"));
        Map<String, String> quotas = new LinkedHashMap<>();
        Object raw = data.get("quotas");
        if (raw instanceof Map<?, ?> map) {
            map.forEach((key, value) -> quotas.put(String.valueOf(key), String.valueOf(value)));
        }
        return quotas;
    }

    @Override
    public List<String> missingUnits(String tenantId, List<String> requiredUnits) {
        Map<String, Object> body = Map.of("tenantId", tenantId,
                "requiredUnits", requiredUnits == null ? List.of() : requiredUnits);
        Map<String, Object> data = data(post("/api/internal/billing/entitlement-check", body, null));
        List<String> missing = new ArrayList<>();
        Object raw = data.get("missingUnits");
        if (raw instanceof List<?> list) {
            list.forEach(item -> missing.add(String.valueOf(item)));
        }
        return missing;
    }

    @Override
    public void addUnit(String subscriptionId, String unitCode, String idempotencyKey) {
        Map<String, Object> body = Map.of("itemType", "UNIT", "itemCode", unitCode,
                "quantity", 1, "action", "ADD", "effectiveMode", "IMMEDIATE");
        post("/api/internal/billing/subscriptions/" + subscriptionId + "/items", body, idempotencyKey);
    }

    private Map<String, Object> get(String path) {
        try {
            return parse(restClient.get().uri(path).retrieve().body(String.class));
        } catch (RestClientResponseException ex) {
            throw upstream(ex);
        } catch (ResourceAccessException ex) {
            throw new ApiException("FL120701", "计费服务不可用，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private Map<String, Object> post(String path, Object body, String idempotencyKey) {
        try {
            RestClient.RequestBodySpec spec = restClient.post().uri(path)
                    .contentType(MediaType.APPLICATION_JSON);
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                spec = spec.header("X-FL-Idempotency-Key", idempotencyKey);
            }
            return parse(spec.body(body).retrieve().body(String.class));
        } catch (RestClientResponseException ex) {
            throw upstream(ex);
        } catch (ResourceAccessException ex) {
            throw new ApiException("FL120701", "计费服务不可用，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private Map<String, Object> parse(String json) {
        try {
            Map<String, Object> node = objectMapper.readValue(json == null ? "{}" : json,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            return node;
        } catch (JsonProcessingException ex) {
            throw new ApiException("FL120701", "计费服务响应格式非法", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> data(Map<String, Object> response) {
        Object data = response.get("data");
        return data instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static ApiException upstream(RestClientResponseException ex) {
        String code = "FL120701";
        String message = "计费服务调用失败";
        try {
            Map<String, Object> body = new ObjectMapper().readValue(ex.getResponseBodyAsString(),
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            if (body.get("code") != null) {
                code = String.valueOf(body.get("code"));
            }
            if (body.get("message") != null) {
                message = String.valueOf(body.get("message"));
            }
        } catch (JsonProcessingException ignored) {
            // 非标准错误体：保留默认码
        }
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        return new ApiException(code, message, status == null ? HttpStatus.SERVICE_UNAVAILABLE : status);
    }

    @SuppressWarnings("unchecked")
    private static SubscriptionSnapshot toSnapshot(Map<String, Object> data) {
        List<String> units = new ArrayList<>();
        Object rawUnits = data.get("units");
        if (rawUnits instanceof List<?> list) {
            list.forEach(item -> units.add(String.valueOf(item)));
        }
        Map<String, String> features = new LinkedHashMap<>();
        Object rawFeatures = data.get("features");
        if (rawFeatures instanceof Map<?, ?> map) {
            map.forEach((key, value) -> features.put(String.valueOf(key), String.valueOf(value)));
        }
        Map<String, String> quotas = new LinkedHashMap<>();
        Object rawQuotas = data.get("quotas");
        if (rawQuotas instanceof Map<?, ?> map) {
            map.forEach((key, value) -> quotas.put(String.valueOf(key), String.valueOf(value)));
        }
        return new SubscriptionSnapshot(string(data.get("tenantId")),
                string(data.get("subscriptionId")), string(data.get("planCode")),
                number(data.get("planVersion")), string(data.get("subscriptionStatus"),
                string(data.get("status"))), number(data.get("seats")),
                string(data.get("seatPrice")), units, features, quotas,
                string(data.get("currentPeriodStart")), string(data.get("currentPeriodEnd")),
                string(data.get("trialEndAt")));
    }

    private static String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String string(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static int number(Object value) {
        return value instanceof Number number ? number.intValue()
                : value == null ? 0 : Integer.parseInt(String.valueOf(value));
    }
}
