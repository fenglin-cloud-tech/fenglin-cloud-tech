package com.fenglin.cloud.expense.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.serviceauth.ServiceAuthInterceptor;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/**
 * 费用域跨域客户端：PM 项目校验（C8）与 FIN 预算占用/释放。
 * 地址未配置即视为未启用联动；开关打开但地址缺失时返回 503，避免静默跳过。
 */
@Component
public class ExpenseIntegrationClient {

    private static final Logger log = LoggerFactory.getLogger(ExpenseIntegrationClient.class);

    private final RestClient pm;
    private final RestClient fin;

    public ExpenseIntegrationClient(@Value("${fl.expense.pm-base-url:}") String pmBaseUrl,
                                    @Value("${fl.expense.fin-base-url:}") String finBaseUrl,
                                    @Value("${fl.expense.integration-timeout-ms:1500}")
                                    long timeoutMillis,
                                    ServiceTokenService tokenService) {
        Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
        this.pm = client(pmBaseUrl, timeout, tokenService);
        this.fin = client(finBaseUrl, timeout, tokenService);
    }

    private static RestClient client(String baseUrl, Duration timeout,
                                     ServiceTokenService tokenService) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return null;
        }
        HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                .requestInterceptor(new ServiceAuthInterceptor(tokenService)).build();
    }

    public boolean pmConfigured() {
        return pm != null;
    }

    public boolean finConfigured() {
        return fin != null;
    }

    /** 校验项目存在且已立项，返回 projectNo；不存在返回 422。 */
    public String requireProject(String tenantId, String projectId) {
        if (pm == null) {
            throw ApiException.serviceUnavailable("项目联动已启用但未配置 PM 地址");
        }
        JsonNode data = exchange(pm, tenantId, "GET", "/api/internal/pm/projects/" + projectId,
                null, "PM 项目校验");
        String status = data.path("status").asText("");
        if (!"APPROVED".equals(status) && !"ACTIVE".equals(status)
                && !"PERFORMING".equals(status)) {
            throw ApiException.unprocessable("项目未立项，不能提交关联报销：" + projectId);
        }
        return data.path("projectNo").asText(null);
    }

    /**
     * 处理预算，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 预算
     */
    public JsonNode commitBudget(String tenantId, Map<String, Object> body) {
        if (fin == null) {
            throw ApiException.serviceUnavailable("预算强控已启用但未配置 FIN 地址");
        }
        return exchange(fin, tenantId, "POST", "/api/internal/fin/budget/commit", body,
                "FIN 预算占用");
    }

    /**
     * 处理预算，入参依次为租户标识、reportId 入参、变更原因。
     *
     * @param tenantId 租户标识
     *
     * @param reportId reportId 入参
     *
     * @param reason 变更原因
     */
    public void releaseBudget(String tenantId, String reportId, String reason) {
        if (fin == null) {
            return;
        }
        try {
            exchange(fin, tenantId, "POST", "/api/internal/fin/budget/release",
                    Map.of("businessType", "EXPENSE_REPORT", "businessId", reportId,
                            "reason", reason), "FIN 预算释放");
        } catch (RuntimeException ex) {
            log.warn("[expense] 释放预算失败 reportId={} error={}", reportId, ex);
        }
    }

    private static JsonNode exchange(RestClient client, String tenantId, String method, String uri,
                                     Map<String, Object> body, String label) {
        try {
            RestClient.RequestBodySpec spec = client.method(
                            HttpMethod.valueOf(method))
                    .uri(uri)
                    .header("X-FL-User", "fl-biz-expense")
                    .header("X-FL-User-Name", "fl-biz-expense")
                    .header("X-FL-Client", "fl-biz-expense")
                    .header("X-FL-Tenant", tenantId);
            if (body != null) {
                spec.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            JsonNode response = spec.retrieve().body(JsonNode.class);
            if (response == null || !"OK".equals(response.path("code").asText(""))) {
                String message = response == null ? "无响应"
                        : response.path("message").asText("下游返回失败");
                throw ApiException.conflict(label + "失败：" + message);
            }
            return response.path("data");
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw ApiException.conflict(label + "调用失败：" + rootMessage(ex));
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName()
                : current.getMessage();
    }
}
