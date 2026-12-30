package com.fenglin.cloud.crm.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.serviceauth.ServiceAuthInterceptor;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/**
 * 客户域跨域集成客户端：SCM 库存预留/出库/退货、FIN 开票/收款/预算、GRC 合同。
 *
 * <p>地址未配置时 {@code *Configured()} 返回 false，调用方按租户开关决定是否走本域逻辑；
 * 开关已打开但地址缺失时返回 503，避免「看起来已联动、实际静默跳过」。</p>
 */
@Component
public class CrmIntegrationClient {

    private static final Logger log = LoggerFactory.getLogger(CrmIntegrationClient.class);

    private final RestClient scm;
    private final RestClient fin;
    private final RestClient grc;

    public CrmIntegrationClient(@Value("${fl.crm.scm-base-url:}") String scmBaseUrl,
                                @Value("${fl.crm.fin-base-url:}") String finBaseUrl,
                                @Value("${fl.crm.grc-base-url:}") String grcBaseUrl,
                                @Value("${fl.crm.integration-timeout-ms:1500}") long timeoutMillis,
                                ServiceTokenService tokenService) {
        Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
        this.scm = client(scmBaseUrl, timeout, tokenService);
        this.fin = client(finBaseUrl, timeout, tokenService);
        this.grc = client(grcBaseUrl, timeout, tokenService);
    }

    private static RestClient client(String baseUrl, Duration timeout,
                                     ServiceTokenService
                                             tokenService) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return null;
        }
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory)
                .requestInterceptor(new ServiceAuthInterceptor(
                        tokenService))
                .build();
    }

    public boolean scmConfigured() {
        return scm != null;
    }

    public boolean finConfigured() {
        return fin != null;
    }

    public boolean grcConfigured() {
        return grc != null;
    }

    // ---------------------------------------------------------------- SCM

    /**
     * 处理相关数据，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 相关数据
     */
    public JsonNode reserve(String tenantId, Map<String, Object> body) {
        return post(scm, tenantId, "/api/internal/scm/stock-reservations", body, "SCM 库存预留");
    }

    /**
     * 处理相关数据，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 相关数据
     */
    public JsonNode issue(String tenantId, Map<String, Object> body) {
        return post(scm, tenantId, "/api/internal/scm/stock-issues", body, "SCM 库存出库");
    }

    /**
     * 处理相关数据，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 相关数据
     */
    public JsonNode stockReturns(String tenantId, Map<String, Object> body) {
        return post(scm, tenantId, "/api/internal/scm/stock-returns", body, "SCM 销售退货入库");
    }

    /**
     * 处理相关数据，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 相关数据
     */
    public JsonNode releaseReservations(String tenantId, Map<String, Object> body) {
        return post(scm, tenantId, "/api/internal/scm/stock-reservations/release", body,
                "SCM 预留释放");
    }

    // ---------------------------------------------------------------- FIN

    /**
     * 处理发票，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 发票
     */
    public JsonNode financeInvoice(String tenantId, Map<String, Object> body) {
        return post(fin, tenantId, "/api/internal/fin/ar/invoices/from-order", body, "FIN 订单开票");
    }

    /**
     * 处理相关数据，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 相关数据
     */
    public JsonNode financeReceipt(String tenantId, Map<String, Object> body) {
        return post(fin, tenantId, "/api/internal/fin/ar/receipts/from-order", body, "FIN 订单收款");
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
        return post(fin, tenantId, "/api/internal/fin/budget/commit", body, "FIN 预算占用");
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
    public JsonNode releaseBudget(String tenantId, Map<String, Object> body) {
        return post(fin, tenantId, "/api/internal/fin/budget/release", body, "FIN 预算释放");
    }

    // ---------------------------------------------------------------- GRC

    /**
     * 处理治理合规合同，入参依次为租户标识、请求体。
     *
     * @param tenantId 租户标识
     *
     * @param body 请求体
     *
     * @return 治理合规合同
     */
    public JsonNode grcCreateContract(String tenantId, Map<String, Object> body) {
        return post(grc, tenantId, "/api/internal/grc/contracts", body, "GRC 合同创建");
    }

    /**
     * 处理治理合规合同，入参依次为租户标识、合同。
     *
     * @param tenantId 租户标识
     *
     * @param contractId 合同
     *
     * @return 治理合规合同
     */
    public JsonNode grcSubmitContract(String tenantId, String contractId) {
        return post(grc, tenantId, "/api/internal/grc/contracts/" + contractId + "/submit",
                Map.of(), "GRC 合同提交");
    }

    /**
     * 处理治理合规合同，入参依次为租户标识、合同。
     *
     * @param tenantId 租户标识
     *
     * @param contractId 合同
     *
     * @return 治理合规合同
     */
    public JsonNode grcSignContract(String tenantId, String contractId) {
        return post(grc, tenantId, "/api/internal/grc/contracts/" + contractId + "/sign",
                Map.of("signType", "INTERNAL"), "GRC 合同签署");
    }

    /**
     * 处理治理合规合同，入参依次为租户标识、合同、变更原因。
     *
     * @param tenantId 租户标识
     *
     * @param contractId 合同
     *
     * @param reason 变更原因
     *
     * @return 治理合规合同
     */
    public JsonNode grcTerminateContract(String tenantId, String contractId, String reason) {
        return post(grc, tenantId, "/api/internal/grc/contracts/" + contractId + "/terminate",
                Map.of("reason", reason == null ? "" : reason), "GRC 合同终止");
    }

    /**
     * 处理治理合规合同，入参依次为租户标识、合同。
     *
     * @param tenantId 租户标识
     *
     * @param contractId 合同
     *
     * @return 治理合规合同
     */
    public JsonNode grcEffectiveContract(String tenantId, String contractId) {
        return post(grc, tenantId, "/api/internal/grc/contracts/" + contractId + "/effective",
                Map.of(), "GRC 合同生效");
    }

    // ---------------------------------------------------------------- 内部

    private static JsonNode post(RestClient client, String tenantId, String uri,
                                 Map<String, Object> body, String label) {
        if (client == null) {
            throw ApiException.serviceUnavailable(label + "失败：未配置下游服务地址");
        }
        JsonNode response;
        try {
            response = client.post()
                    .uri(uri)
                    .header("X-FL-User", "fl-biz-crm")
                    .header("X-FL-User-Name", "fl-biz-crm")
                    .header("X-FL-Client", "fl-biz-crm")
                    .header("X-FL-Tenant", tenantId == null ? "" : tenantId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException ex) {
            log.warn("[crm-integration] {}调用失败 tenant={} uri={} error={}", label, tenantId, uri, ex.toString());
            throw ApiException.conflict(label + "调用失败：" + rootMessage(ex));
        }
        if (response == null || !"OK".equals(response.path("code").asText(""))) {
            String message = response == null ? "无响应"
                    : response.path("message").asText("下游返回失败");
            throw ApiException.conflict(label + "失败：" + message);
        }
        return response.path("data");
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
