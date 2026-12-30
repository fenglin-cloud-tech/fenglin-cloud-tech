package com.fenglin.cloud.hcm.service;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.hcm.dto.HcmDtos;

/**
 * IAM 账号联动客户端：入职开通账号、离职停用、调岗同步组织归属。
 * 账号由 IAM 中台统一签发，HCM 只在员工档案保存 iam_user_id 引用；
 * 未配置服务地址或调用失败时按 503 失败处理，避免产生无账号的“假入职”数据。
 */
@Component
public class IamAccountClient {

    private static final Logger log = LoggerFactory.getLogger(IamAccountClient.class);

    private final RestClient restClient;

    public IamAccountClient(@Value("${fl.hcm.iam-base-url:}") String baseUrl,
                            @Value("${fl.hcm.iam-timeout-ms:1200}") long timeoutMillis,
                            ServiceTokenService
                                    serviceTokenService) {
        if (baseUrl == null || baseUrl.isBlank()) {
            this.restClient = null;
        } else {
            Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
            HttpClient httpClient = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(timeout)
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(timeout);
            this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                    .requestInterceptor(new com.fenglin.cloud.common.serviceauth
                            .ServiceAuthInterceptor(serviceTokenService))
                    .build();
        }
    }

    public HcmDtos.IamAccount provision(String tenantId, String usernameSeed, String displayName,
                                        String employeeId, String departmentId, String positionId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", tenantId);
        body.put("username", usernameSeed);
        body.put("displayName", displayName);
        body.put("employeeId", employeeId);
        body.put("departmentId", departmentId);
        body.put("positionId", positionId);
        JsonNode data = post("/api/internal/iam/accounts", tenantId, body, "开通 IAM 账号");
        return new HcmDtos.IamAccount(data.path("userId").asText(null),
                data.path("username").asText(null), data.path("status").asText(null));
    }

    /**
     * 停用相关数据，入参依次为租户标识、用户标识、变更原因。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @param reason 变更原因
     */
    public void disable(String tenantId, String userId, String reason) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("reason", reason);
        post("/api/internal/iam/accounts/" + userId + "/disable", tenantId, body, "停用 IAM 账号");
    }

    /**
     * 更新组织，入参依次为租户标识、用户标识、departmentId 入参、positionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param userId 用户标识
     *
     * @param departmentId departmentId 入参
     *
     * @param positionId positionId 入参
     */
    public void updateOrg(String tenantId, String userId, String departmentId, String positionId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("departmentId", departmentId);
        body.put("positionId", positionId);
        put("/api/internal/iam/accounts/" + userId + "/org", tenantId, body, "同步 IAM 组织归属");
    }

    private JsonNode post(String uri, String tenantId, Map<String, Object> body, String action) {
        return exchange(uri, tenantId, body, action, false);
    }

    private JsonNode put(String uri, String tenantId, Map<String, Object> body, String action) {
        return exchange(uri, tenantId, body, action, true);
    }

    private JsonNode exchange(String uri, String tenantId, Map<String, Object> body, String action,
                              boolean put) {
        if (restClient == null) {
            throw new ApiException("FL100503", "IAM 账号服务未配置，无法" + action,
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        try {
            RestClient.RequestBodySpec request = (put ? restClient.put() : restClient.post())
                    .uri(uri)
                    .header("X-FL-User", "fl-biz-hcm")
                    .header("X-FL-User-Name", encodedUserName())
                    .header("X-FL-Tenant", tenantId)
                    .header("X-FL-Client", "fl-biz-hcm")
                    .contentType(MediaType.APPLICATION_JSON);
            String requestId = TenantContext.requestId();
            if (requestId != null && !requestId.isBlank()) {
                request.header("X-FL-Request-Id", requestId);
            }
            JsonNode response = request.body(body).retrieve().body(JsonNode.class);
            if (response == null) {
                throw new IllegalStateException("IAM 返回空响应");
            }
            String code = response.path("code").asText("");
            if (!"OK".equals(code)) {
                throw new IllegalStateException("IAM 返回失败：" + code + " "
                        + response.path("message").asText(""));
            }
            return response.path("data");
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("IAM 账号联动失败：action={}, tenant={}, uri={}, error={}",
                    action, tenantId, uri, ex.toString());
            throw new ApiException("FL100503", "IAM 账号服务不可用，无法" + action,
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /**
     * HTTP 头只允许 ASCII；与网关保持一致，使用 b64: 前缀编码中文操作人，IAM 过滤器负责解码。
     */
    private static String encodedUserName() {
        return "b64:" + Base64.getEncoder()
                .encodeToString("HCM服务".getBytes(StandardCharsets.UTF_8));
    }
}
