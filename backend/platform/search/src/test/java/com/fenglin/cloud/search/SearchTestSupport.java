package com.fenglin.cloud.search;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 测试身份头：模拟网关认证后注入的受信头（四层 ACL 全部在头/令牌中）。
 */
final class SearchTestSupport {

    private SearchTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenant,
                                            String user, String units, String scope,
                                            String orgPath, String... permissions) {
        MockHttpServletRequestBuilder request = builder
                .header("X-FL-User", user)
                .header("X-FL-User-Name", "测试用户")
                .header("X-FL-Tenant", tenant)
                .header("X-FL-Roles", "EMPLOYEE")
                .header("X-FL-Perms", String.join(",", permissions));
        if (units != null) {
            request.header("X-FL-Units", units);
        }
        if (scope != null) {
            request.header("X-FL-Data-Scope", scope);
        }
        if (orgPath != null) {
            request.header("X-FL-Org-Path", orgPath);
        }
        return request;
    }

    static MockHttpServletRequestBuilder internal(MockHttpServletRequestBuilder builder,
                                                  String tenant) {
        return builder
                .header("X-FL-User", "service-sync")
                .header("X-FL-User-Name", "索引同步")
                .header("X-FL-Tenant", tenant);
    }

    static MockHttpServletRequestBuilder event(MockHttpServletRequestBuilder builder, String tenant,
                                               String topic) {
        return internal(builder, tenant).header("X-FL-Event-Topic", topic)
                .contentType(MediaType.APPLICATION_JSON);
    }

    static MockHttpServletRequestBuilder upsert(String tenant, String type, String docId,
                                                String key, String body) {
        return internal(put("/api/internal/search/documents/{type}/{docId}", type, docId), tenant)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    static String doc(String tenant, String type, String docId, String title, String summary,
                      String body, String unitCode, String permissionCode, String ownerId,
                      String orgPath, String appId, String status, int version) {
        return """
                {
                  "tenantId": "%s",
                  "type": "%s",
                  "docId": "%s",
                  "title": "%s",
                  "summary": "%s",
                  "body": "%s",
                  "unitCode": "%s",
                  "permissionCode": "%s",
                  "ownerId": "%s",
                  "orgPath": "%s",
                  "appId": "%s",
                  "status": "%s",
                  "tags": ["重点客户"],
                  "url": "/apps/crm/customer/%s",
                  "version": %d,
                  "updatedAt": "2026-12-01T08:00:00Z",
                  "createdAt": "2026-11-20T08:00:00Z"
                }
                """.formatted(tenant, type, docId, title, summary, body, unitCode, permissionCode,
                ownerId, orgPath, appId, status, docId, version);
    }
}
