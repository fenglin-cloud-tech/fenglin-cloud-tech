package com.fenglin.cloud.expense.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/**
 * 审批回退候选查询：直属上级缺失、上级已离职/无平台账号或金额超过配置阈值时，
 * 从 IAM 内部接口获取租户管理员（优先）或 HR 管理员作为审批人。
 */
@Component
public class TenantApproverClient {

    private static final Logger log = LoggerFactory.getLogger(TenantApproverClient.class);

    private final RestClient restClient;

    public TenantApproverClient(@Value("${fl.expense.iam-base-url:}") String baseUrl,
                                @Value("${fl.expense.iam-timeout-ms:1200}") long timeoutMillis,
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

    /**
     * 查询相关数据，入参依次为租户标识、excludeUserId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param excludeUserId excludeUserId 入参
     *
     * @return 相关数据
     */
    public Optional<Approver> findFallback(String tenantId, String excludeUserId) {
        if (restClient == null) {
            return Optional.empty();
        }
        try {
            String uri = "/api/internal/iam/approvers";
            if (excludeUserId != null && !excludeUserId.isBlank()) {
                uri += "?excludeUserId=" + excludeUserId;
            }
            JsonNode response = restClient.get()
                    .uri(uri)
                    .header("X-FL-User", "fl-biz-expense")
                    .header("X-FL-Client", "fl-biz-expense")
                    .header("X-FL-Tenant", tenantId)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null || !"OK".equals(response.path("code").asText(""))) {
                return Optional.empty();
            }
            for (JsonNode node : response.path("data")) {
                String userId = node.path("userId").asText(null);
                if (userId == null || userId.isBlank()) {
                    continue;
                }
                String displayName = node.path("displayName").asText(null);
                String role = node.path("role").asText("TENANT_ADMIN");
                return Optional.of(new Approver(userId, displayName, role));
            }
            return Optional.empty();
        } catch (RuntimeException ex) {
            log.warn("[expense-approver] 查询回退审批人失败，tenant={}, error={}", tenantId,
                    ex.toString());
            return Optional.empty();
        }
    }

    /**
     * 费用报销记录，作为费用报销域内部传递的数据载体。
     */
    public record Approver(String userId, String displayName, String source) {
    }
}
