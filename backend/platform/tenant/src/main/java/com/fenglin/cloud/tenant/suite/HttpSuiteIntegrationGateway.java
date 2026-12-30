package com.fenglin.cloud.tenant.suite;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.serviceauth.ServiceAuthInterceptor;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/**
 * 下游内部接口客户端：工作台 {@code /api/internal/workbench/**} 与
 * IAM {@code /api/internal/iam/**}（设计 04 §2.3.1）。
 *
 * <p>下游未配置时降级为 skipped，步骤产物仍写入 payload，安装结果可查询；
 * 配置后调用失败按 FL110701 让步骤失败，支持重试。</p>
 */
@Component
public class HttpSuiteIntegrationGateway implements SuiteIntegrationGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpSuiteIntegrationGateway.class);

    private final RestClient workbench;
    private final RestClient iam;

    public HttpSuiteIntegrationGateway(
            @Value("${fl.suite.integration.workbench-base-url:}") String workbenchUrl,
            @Value("${fl.suite.integration.iam-base-url:}") String iamUrl,
            @Value("${fl.suite.integration.timeout-ms:3000}") long timeoutMillis,
            ServiceTokenService serviceTokenService) {
        Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
        this.workbench = client(workbenchUrl, timeout, serviceTokenService);
        this.iam = client(iamUrl, timeout, serviceTokenService);
    }

    private static RestClient client(String baseUrl, Duration timeout,
                                     ServiceTokenService serviceTokenService) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return null;
        }
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                .requestInterceptor(new ServiceAuthInterceptor(serviceTokenService))
                .build();
    }

    @Override
    public IntegrationResult materializeApps(String tenantId, String suiteCode, String version,
                                             List<AppSpec> apps, String idempotencyKey) {
        if (workbench == null) {
            return IntegrationResult.skipped("未配置 fl.suite.integration.workbench-base-url");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", tenantId);
        body.put("suiteCode", suiteCode);
        body.put("version", version);
        body.put("apps", apps);
        JsonNode data = post(workbench, "/api/internal/workbench/apps/materialize", tenantId,
                idempotencyKey, body);
        return new IntegrationResult(true, "工作台应用物化完成", toMap(data));
    }

    @Override
    public IntegrationResult disableApps(String tenantId, String suiteCode, List<String> appIds,
                                         String reason, String idempotencyKey) {
        if (workbench == null) {
            return IntegrationResult.skipped("未配置 fl.suite.integration.workbench-base-url");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", tenantId);
        body.put("suiteCode", suiteCode);
        body.put("appIds", appIds);
        body.put("reason", reason);
        JsonNode data = post(workbench, "/api/internal/workbench/apps/disable", tenantId,
                idempotencyKey, body);
        return new IntegrationResult(true, "工作台应用停用完成", toMap(data));
    }

    @Override
    public IntegrationResult applyRoles(String tenantId, String suiteCode, String version,
                                        List<RoleSpec> roles, String idempotencyKey) {
        if (iam == null) {
            return IntegrationResult.skipped("未配置 fl.suite.integration.iam-base-url");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("suiteCode", suiteCode);
        body.put("version", version);
        body.put("roles", roles);
        JsonNode data = post(iam, "/api/internal/iam/tenants/" + tenantId + "/roles", tenantId,
                idempotencyKey, body);
        return new IntegrationResult(true, "IAM 角色下发完成", toMap(data));
    }

    @Override
    public IntegrationResult disableRoles(String tenantId, String suiteCode,
                                          String idempotencyKey) {
        if (iam == null) {
            return IntegrationResult.skipped("未配置 fl.suite.integration.iam-base-url");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("suiteCode", suiteCode);
        JsonNode data = post(iam, "/api/internal/iam/tenants/" + tenantId + "/roles/disable",
                tenantId, idempotencyKey, body);
        return new IntegrationResult(true, "IAM 角色停用完成", toMap(data));
    }

    private JsonNode post(RestClient client, String path, String tenantId, String idempotencyKey,
                          Map<String, Object> body) {
        try {
            JsonNode response = client.post().uri(path)
                    .header("X-FL-User", "suite-installer")
                    .header("X-FL-User-Name", "suite-installer")
                    .header("X-FL-Tenant", tenantId)
                    .header("X-FL-Idempotency-Key", idempotencyKey)
                    .header("Idempotency-Key", idempotencyKey)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null) {
                throw SuiteErrors.downstreamUnavailable("下游内部接口返回空响应：" + path);
            }
            if (!"OK".equals(response.path("code").asText())) {
                throw SuiteErrors.downstreamUnavailable("下游内部接口失败：" + path + "，code="
                        + response.path("code").asText());
            }
            return response.path("data");
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("调用下游内部接口失败：{}，原因={}", path, ex.getMessage());
            throw SuiteErrors.downstreamUnavailable("下游依赖不可用：" + path);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return Map.of();
        }
        return SuiteJson.MAPPER.convertValue(node, Map.class);
    }
}
