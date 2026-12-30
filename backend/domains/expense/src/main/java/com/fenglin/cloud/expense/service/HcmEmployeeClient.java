package com.fenglin.cloud.expense.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.serviceauth.ServiceTokenService;

/**
 * HCM 员工组织投影同步客户端：启动时全量同步，或在费用域首次遇到未投影员工时按租户兜底同步。
 * 调用 HCM 内部接口 /internal/hcm/employees，不经过用户端网关。
 */
@Component
public class HcmEmployeeClient {

    private static final Logger log = LoggerFactory.getLogger(HcmEmployeeClient.class);

    private final RestClient restClient;

    public HcmEmployeeClient(@Value("${fl.expense.hcm-base-url:}") String baseUrl,
                             @Value("${fl.expense.hcm-timeout-ms:1500}") long timeoutMillis,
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

    public boolean configured() {
        return restClient != null;
    }

    /**
     * 拉取相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<EmployeeProjectionService.Projection> fetch(String tenantId) {
        if (restClient == null) {
            return List.of();
        }
        String uri = "/internal/hcm/employees";
        if (tenantId != null && !tenantId.isBlank()) {
            uri += "?tenantId=" + tenantId;
        }
        JsonNode response = restClient.get()
                .uri(uri)
                .header("X-FL-User", "fl-biz-expense")
                .header("X-FL-Client", "fl-biz-expense")
                .header("X-FL-Tenant", tenantId == null ? "" : tenantId)
                .retrieve()
                .body(JsonNode.class);
        if (response == null || !"OK".equals(response.path("code").asText(""))) {
            throw new IllegalStateException("HCM 员工投影同步返回失败");
        }
        List<EmployeeProjectionService.Projection> items = new ArrayList<>();
        for (JsonNode node : response.path("data")) {
            String itemTenant = text(node, "tenantId");
            String employeeId = text(node, "employeeId");
            if (itemTenant == null || employeeId == null) {
                continue;
            }
            items.add(new EmployeeProjectionService.Projection(itemTenant, employeeId,
                    text(node, "employeeNo"), text(node, "name"), text(node, "iamUserId"),
                    text(node, "departmentId"), text(node, "departmentName"),
                    text(node, "costCenter"), text(node, "managerId"), text(node, "managerName"),
                    text(node, "status")));
        }
        return items;
    }

    /**
     * 拉取存储，入参依次为投影服务、租户标识。
     *
     * @param projectionService 投影服务
     *
     * @param tenantId 租户标识
     */
    public void fetchAndStore(EmployeeProjectionService projectionService, String tenantId) {
        if (restClient == null) {
            return;
        }
        try {
            List<EmployeeProjectionService.Projection> items = fetch(tenantId);
            int count = projectionService.replaceFromSync(items);
            log.info("[expense-hcm] 已同步员工投影 {} 条，tenant={}", count,
                    tenantId == null ? "ALL" : tenantId);
        } catch (RuntimeException ex) {
            log.warn("[expense-hcm] 员工投影同步失败，tenant={}, error={}",
                    tenantId == null ? "ALL" : tenantId, ex.toString());
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}
