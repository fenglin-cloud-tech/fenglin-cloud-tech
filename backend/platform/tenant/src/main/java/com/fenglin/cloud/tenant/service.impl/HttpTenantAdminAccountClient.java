package com.fenglin.cloud.tenant.service.impl;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.tenant.service.TenantAdminAccountClient;

/**
 * IAM 内部账号 HTTP 适配：POST /api/internal/iam/accounts 建号并取激活令牌；
 * 账号已存在（FL100409）时按 employeeId 补发令牌，保证开通 Saga 可重试。
 *
 * <p>租户身份通过 X-FL-Tenant 透传，IAM 侧以请求头派生租户，禁止跨租户建号。</p>
 */
@Component
public class HttpTenantAdminAccountClient implements TenantAdminAccountClient {

    private static final String EMPLOYEE_EXISTS = "FL100409";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public HttpTenantAdminAccountClient(
            @Value("${fl.iam.base-url:http://localhost:8081}") String baseUrl,
            ObjectMapper objectMapper) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    @Override
    public Result ensureAdmin(String tenantId, String tenantName, String username,
                              String displayName, String employeeId, String mobile, String email) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", tenantId);
        body.put("tenantName", tenantName);
        body.put("username", username);
        body.put("displayName", displayName);
        body.put("employeeId", employeeId);
        body.put("roleCode", "TENANT_ADMIN");
        body.put("mobile", mobile);
        body.put("email", email);
        try {
            JsonNode data = data(post("/api/internal/iam/accounts", body, tenantId));
            return new Result(data.path("userId").asText(), data.path("username").asText(username),
                    employeeId, data.path("status").asText("PENDING"),
                    data.path("activationToken").asText(null),
                    data.path("activationExpiresAt").asText(null),
                    data.path("roleCode").asText("TENANT_ADMIN"));
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.CONFLICT.value()
                    && EMPLOYEE_EXISTS.equals(code(ex.getResponseBodyAsString()))) {
                return reissueByEmployee(tenantId, employeeId, username, displayName);
            }
            throw unavailable(ex.getMessage());
        } catch (ResourceAccessException ex) {
            throw unavailable(ex.getMessage());
        }
    }

    @Override
    public Result reissue(String tenantId, String userId) {
        try {
            JsonNode data = data(post("/api/internal/iam/accounts/" + userId
                    + "/activation-token", Map.of(), tenantId));
            return new Result(data.path("userId").asText(userId), null, null, "PENDING",
                    data.path("activationToken").asText(null),
                    data.path("activationExpiresAt").asText(null), "TENANT_ADMIN");
        } catch (RuntimeException ex) {
            throw unavailable(ex.getMessage());
        }
    }

    private Result reissueByEmployee(String tenantId, String employeeId, String username,
                                     String displayName) {
        JsonNode data = data(post("/api/internal/iam/accounts/by-employee/"
                + employeeId + "/activation-token", Map.of(), tenantId));
        return new Result(data.path("userId").asText(), username, employeeId, "PENDING",
                data.path("activationToken").asText(null),
                data.path("activationExpiresAt").asText(null), "TENANT_ADMIN");
    }

    private JsonNode post(String path, Object body, String tenantId) {
        return restClient.post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-FL-User", "provisioner")
                .header("X-FL-User-Name", "provisioner")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", "PLATFORM_ADMIN")
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    private JsonNode data(JsonNode response) {
        if (response == null || !response.hasNonNull("data")) {
            throw unavailable("IAM 开通响应缺少 data");
        }
        return response.path("data");
    }

    private String code(String body) {
        try {
            return objectMapper.readTree(body == null ? "{}" : body).path("code").asText();
        } catch (JsonProcessingException ex) {
            // 错误体非标准 JSON 时按空错误码处理，交由上层统一返回 FL120701
            return "";
        }
    }

    private static ApiException unavailable(String message) {
        return new ApiException("FL120701", "IAM 账号服务不可用：" + message,
                HttpStatus.SERVICE_UNAVAILABLE);
    }
}
