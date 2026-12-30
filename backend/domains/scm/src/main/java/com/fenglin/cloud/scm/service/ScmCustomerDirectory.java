package com.fenglin.cloud.scm.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.fenglin.cloud.common.serviceauth.ServiceAuthInterceptor;
import com.fenglin.cloud.common.serviceauth.ServiceTokenService;
import com.fenglin.cloud.scm.dto.ScmMasterDataDtos.TmsCustomer;

/**
 * TMS 客户来源：CRM 客户域（优先） → SCM 客户主数据 → 运单快照兜底。
 *
 * <p>客户域是客户档案的唯一事实来源，SCM 只保存运输侧需要的名称与联系人：
 * 配置 {@code fl.scm.crm-base-url} 时先读 CRM 账号，读不到（未部署/无权限/超时）
 * 再回落到 {@code scm_customer}；两者都没有时用历史运单快照，保证老租户升级后下拉不为空。</p>
 */
@Service
public class ScmCustomerDirectory {

    private static final Logger log = LoggerFactory.getLogger(ScmCustomerDirectory.class);
    private static final int LIMIT = 500;

    private final JdbcTemplate jdbc;
    private final RestClient crm;

    public ScmCustomerDirectory(JdbcTemplate jdbc,
                                @Value("${fl.scm.crm-base-url:}") String crmBaseUrl,
                                @Value("${fl.scm.integration-timeout-ms:1500}") long timeoutMillis,
                                ServiceTokenService tokenService) {
        this.jdbc = jdbc;
        if (crmBaseUrl == null || crmBaseUrl.isBlank()) {
            this.crm = null;
            return;
        }
        Duration timeout = Duration.ofMillis(Math.max(200, timeoutMillis));
        HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        this.crm = RestClient.builder().baseUrl(crmBaseUrl).requestFactory(factory)
                .requestInterceptor(new ServiceAuthInterceptor(tokenService)).build();
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<TmsCustomer> customers() {
        String tenantId = ScmSupport.requireTenant();
        Map<String, TmsCustomer> merged = new LinkedHashMap<>();
        crmCustomers(tenantId).forEach(item -> merged.putIfAbsent(item.id(), item));
        masterCustomers(tenantId).forEach(item -> merged.putIfAbsent(item.id(), item));
        snapshotCustomers(tenantId).forEach(item -> merged.putIfAbsent(item.id(), item));
        return new ArrayList<>(merged.values());
    }

    /** CRM 客户账号；未配置或调用失败时返回空列表，由 SCM 主数据兜底。 */
    private List<TmsCustomer> crmCustomers(String tenantId) {
        if (crm == null) {
            return List.of();
        }
        try {
            JsonNode response = crm.get()
                    .uri("/api/crm/accounts?status=ACTIVE&page=1&size=" + LIMIT)
                    .header("X-FL-User", "fl-biz-scm")
                    .header("X-FL-User-Name", "fl-biz-scm")
                    .header("X-FL-Client", "fl-biz-scm")
                    .header("X-FL-Tenant", tenantId)
                    .retrieve().body(JsonNode.class);
            JsonNode items = response == null ? null : response.path("data").path("items");
            if (items == null || !items.isArray()) {
                return List.of();
            }
            List<TmsCustomer> customers = new ArrayList<>();
            items.forEach(node -> {
                String id = node.path("id").asText("");
                if (id.isBlank()) {
                    return;
                }
                customers.add(new TmsCustomer(id, node.path("code").asText(id),
                        node.path("name").asText(id), null, node.path("phone").asText(null),
                        node.path("city").asText(null)));
            });
            return customers;
        } catch (RuntimeException ex) {
            log.warn("[scm] CRM 客户读取失败，回落 SCM 客户主数据：{}", ex.getMessage());
            return List.of();
        }
    }

    private List<TmsCustomer> masterCustomers(String tenantId) {
        return jdbc.query("""
                SELECT id, code, name, contact_name, contact_phone, city
                  FROM scm_customer
                 WHERE tenant_id = ? AND status = 'ACTIVE'
                 ORDER BY CASE source WHEN 'CRM' THEN 0 ELSE 1 END, code
                 LIMIT ?
                """, (rs, index) -> new TmsCustomer(rs.getString("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("contact_name"),
                        rs.getString("contact_phone"), rs.getString("city")), tenantId, LIMIT);
    }

    private List<TmsCustomer> snapshotCustomers(String tenantId) {
        return jdbc.query("""
                SELECT customer_id, MAX(customer_name) AS customer_name,
                       MAX(customer_contact_name) AS contact_name,
                       MAX(customer_contact_phone) AS contact_phone
                  FROM scm_tms_order
                 WHERE tenant_id = ? AND deleted_at IS NULL
                 GROUP BY customer_id
                 ORDER BY customer_id
                 LIMIT ?
                """, (rs, index) -> {
                    String id = rs.getString("customer_id");
                    return new TmsCustomer(id, id, rs.getString("customer_name"),
                            rs.getString("contact_name"), rs.getString("contact_phone"), null);
                }, tenantId, LIMIT);
    }
}
