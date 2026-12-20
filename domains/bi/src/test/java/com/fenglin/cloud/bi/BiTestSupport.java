package com.fenglin.cloud.bi;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;

/**
 * 数据域测试用身份头与 JSON 构造器：字段与 bi.yaml 契约保持一致。
 */
final class BiTestSupport {

    static final String ALL_PERMISSIONS = "bi:dashboard:read,bi:dashboard:write,"
            + "bi:dashboard:publish,bi:report:read,bi:report:write,bi:metric:read,"
            + "bi:metric:write,bi:asset:read";

    private BiTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "数据域测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }

    static String queryBody(String dimensions, String measures, String filters, String sorts) {
        return """
                {"dimensions":%s,"measures":%s,"filters":%s,"sorts":%s,"limit":100}
                """.formatted(dimensions, measures, filters, sorts);
    }

    static String reportBody(String name, String datasetId, String definition) {
        return """
                {"name":"%s","datasetId":"%s","description":"集成测试报表","status":"SAVED",
                 "tags":["集成测试","收入"],"definition":%s}
                """.formatted(name, datasetId, definition);
    }

    static String dashboardBody(String name, String kpiMeasure, String chartDimension) {
        return """
                {"code":null,"name":"%s","description":"集成测试驾驶舱",
                 "layout":{"columns":12,"rowHeight":80},
                 "filters":[{"field":"period","operator":"EQ","values":["2026-12"]}],
                 "refreshIntervalSec":300,
                 "widgets":[
                   {"code":"kpi_revenue","title":"营业收入","type":"KPI",
                    "datasetId":"ds_order_revenue","measure":"revenue_amount",
                    "aggregation":"%s","unit":"CNY","x":0,"y":0,"w":3,"h":1,
                    "drill":{"type":"DRILL","target":"/apps/bi?tab=analysis","field":"region"}},
                   {"code":"bar_region","title":"区域收入","type":"BAR",
                    "datasetId":"ds_order_revenue","dimension":"%s","measure":"revenue_amount",
                    "aggregation":"SUM","unit":"CNY","x":0,"y":1,"w":12,"h":2}
                 ]}
                """.formatted(name, kpiMeasure, chartDimension);
    }

    static String metricBody(String code, String name, String formula, String caliber) {
        return """
                {"code":"%s","name":"%s","domain":"FIN","type":"DERIVED",
                 "formula":"%s","caliber":"%s","unit":"CNY",
                 "sourceDatasetId":"ds_order_revenue","dimensions":["period","region"],
                 "status":"ACTIVE","ownerId":"u_bi_owner","ownerName":"数据运营组",
                 "description":"集成测试指标","changeNote":"集成测试"}
                """.formatted(code, name, formula, caliber);
    }

    static String readId(MvcResult result) throws Exception {
        return new ObjectMapper().readTree(body(result))
                .path("data").path("id").asText();
    }

    static String readField(MvcResult result, String field) throws Exception {
        return new ObjectMapper().readTree(body(result))
                .path("data").path(field).asText();
    }

    static String readPath(MvcResult result, Object... path) throws Exception {
        var node = new ObjectMapper().readTree(body(result))
                .path("data");
        for (Object segment : path) {
            node = segment instanceof Integer index ? node.path(index)
                    : node.path(String.valueOf(segment));
        }
        return node.asText();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
