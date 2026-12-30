package com.fenglin.cloud.scm.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.serviceauth.ServiceAuthInterceptor;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/** 采购预算跨域客户端：采购订单提交占用 FIN 预算，取消/关闭释放。 */
@Component
public class ScmIntegrationClient {

    private final RestClient fin;

    public ScmIntegrationClient(@Value("${fl.scm.fin-base-url:}") String finBaseUrl,
                                @Value("${fl.scm.integration-timeout-ms:1500}") long timeoutMillis,
                                ServiceTokenService tokenService) {
        if (finBaseUrl == null || finBaseUrl.isBlank()) {
            this.fin = null;
            return;
        }
        Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
        HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        this.fin = RestClient.builder().baseUrl(finBaseUrl).requestFactory(factory)
                .requestInterceptor(new ServiceAuthInterceptor(tokenService)).build();
    }

    public boolean configured() {
        return fin != null;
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
        return post(tenantId, "/api/internal/fin/budget/commit", body, "FIN 采购预算占用");
    }

    /**
     * 处理预算，入参依次为租户标识、订单标识、变更原因。
     *
     * @param tenantId 租户标识
     *
     * @param orderId 订单标识
     *
     * @param reason 变更原因
     */
    public void releaseBudget(String tenantId, String orderId, String reason) {
        if (fin == null) {
            return;
        }
        try {
            post(tenantId, "/api/internal/fin/budget/release", Map.of(
                    "businessType", "SCM_PURCHASE_ORDER", "businessId", orderId,
                    "reason", reason == null ? "" : reason), "FIN 采购预算释放");
        } catch (RuntimeException ignored) {
            // 释放失败以预算占用对账任务兜底，不阻塞采购单取消
        }
    }

    private JsonNode post(String tenantId, String uri, Map<String, Object> body, String label) {
        if (fin == null) {
            throw ApiException.serviceUnavailable(label + "失败：未配置 FIN 地址");
        }
        try {
            JsonNode response = fin.post().uri(uri)
                    .header("X-FL-User", "fl-biz-scm")
                    .header("X-FL-User-Name", "fl-biz-scm")
                    .header("X-FL-Client", "fl-biz-scm")
                    .header("X-FL-Tenant", tenantId)
                    .contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(JsonNode.class);
            if (response == null || !"OK".equals(response.path("code").asText(""))) {
                throw ApiException.conflict(label + "失败："
                        + (response == null ? "无响应" : response.path("message").asText("")));
            }
            return response.path("data");
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw ApiException.conflict(label + "调用失败：" + ex.getMessage());
        }
    }
}
