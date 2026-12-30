package com.fenglin.cloud.oac.service;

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

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/**
 * EAM-02 设施联动适配：访客与门禁只引用 EAM 侧 id，不复制设施台账。
 * 未配置 EAM 地址时按纯引用模式工作；配置后按只读接口校验引用是否存在。
 */
@Component
public class OacEamFacilityClient {

    private static final Logger log = LoggerFactory.getLogger(OacEamFacilityClient.class);

    private final RestClient restClient;

    public OacEamFacilityClient(@Value("${fl.oac.eam-base-url:}") String baseUrl,
                                @Value("${fl.oac.eam-timeout-ms:1200}") long timeoutMillis,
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

    /** 校验 EAM 访客台账引用；返回 REFERENCE（未配置）或 VERIFIED。 */
    public String verifyVisit(String tenantId, String eamVisitId) {
        return verify(tenantId, "/api/eam/facility/visits/", eamVisitId, "访客");
    }

    /** 校验 EAM 门禁授权引用；返回 REFERENCE（未配置）或 VERIFIED。 */
    public String verifyAccess(String tenantId, String eamAccessId) {
        return verify(tenantId, "/api/eam/facility/access-passes/", eamAccessId, "门禁授权");
    }

    // ---------------------------------------------------------------- 报修 / 资产领用联动

    public boolean configured() {
        return restClient != null;
    }

    public JsonNode createWorkOrder(String tenantId,
                                                                  Map<String, Object>
                                                                          body) {
        return post(tenantId, "/api/internal/eam/work-orders", body, "EAM 工单创建");
    }

    public JsonNode closeWorkOrder(String tenantId,
                                                                 String workOrderId) {
        return post(tenantId, "/api/internal/eam/work-orders/" + workOrderId + "/close",
                Map.of(), "EAM 工单关闭");
    }

    public JsonNode issueAsset(String tenantId, String assetId,
                                                             Map<String, Object> body) {
        return post(tenantId, "/api/internal/eam/assets/" + assetId + "/issue", body,
                "EAM 资产领用");
    }

    private JsonNode post(String tenantId, String path,
                                                        Map<String, Object> body,
                                                        String label) {
        if (restClient == null) {
            throw OacSupport.conflict(label + "失败：未配置 EAM 地址");
        }
        JsonNode response;
        try {
            response = restClient.post()
                    .uri(path)
                    .header("X-FL-User", "fl-biz-oac")
                    .header("X-FL-User-Name", "fl-biz-oac")
                    .header("X-FL-Client", "fl-biz-oac")
                    .header("X-FL-Tenant", tenantId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException ex) {
            throw OacSupport.conflict(label + "调用失败：" + ex.getMessage());
        }
        if (response == null || !"OK".equals(response.path("code").asText(""))) {
            throw OacSupport.conflict(label + "失败："
                    + (response == null ? "无响应" : response.path("message").asText("")));
        }
        return response.path("data");
    }

    private String verify(String tenantId, String path, String referenceId, String label) {
        String id = OacSupport.trimToNull(referenceId);
        if (id == null) {
            return "NONE";
        }
        if (restClient == null) {
            return "REFERENCE";
        }
        JsonNode response;
        try {
            response = restClient.get()
                    .uri(path + id)
                    .header("X-FL-User", "fl-biz-oac")
                    .header("X-FL-Client", "fl-biz-oac")
                    .header("X-FL-Tenant", tenantId)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException ex) {
            log.warn("[oac-eam] 校验{}引用失败，按引用模式继续，tenant={}, id={}, error={}", label,
                    tenantId, id, ex.toString());
            return "REFERENCE";
        }
        if (response == null || !"OK".equals(response.path("code").asText(""))) {
            throw OacSupport.conflict(label + "引用无效：" + id);
        }
        return "VERIFIED";
    }
}
