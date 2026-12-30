package com.fenglin.cloud.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;

/**
 * 智能应用域测试用身份头与 JSON 构造器：字段与 ai.yaml 契约保持一致。
 */
final class AiTestSupport {

    static final String ALL_PERMISSIONS = "ai:forecast:read,ai:forecast:run,ai:risk:read,"
            + "ai:audit:read,ai:audit:review,ai:assistant:ask";

    private AiTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "智能应用域测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }

    static String forecastBody(String targetType, String subjectType, String subjectId,
                               String algorithm) {
        return """
                {"targetType":"%s","subjectType":"%s","subjectId":"%s","algorithm":"%s",
                 "horizon":3,"historyPeriods":12,"backtestPoints":3,"confidenceLevel":0.95}
                """.formatted(targetType, subjectType, subjectId, algorithm);
    }

    static String expenseCaseBody(String docId, String docNo, double amount, int attachments) {
        return """
                {"docType":"EXPENSE","docId":"%s","docNo":"%s","title":"集成测试差旅报销",
                 "applicantId":"u_emp_test","applicantName":"测试申请人","department":"财务共享中心",
                 "amount":%s,"currency":"CNY","vendorId":"vnd_test_travel",
                 "vendorName":"测试商旅","vendorRiskLevel":"NORMAL","attachmentCount":%d,
                 "submittedAt":"2026-12-18T09:00:00Z"}
                """.formatted(docId, docNo, amount, attachments);
    }

    static String invoiceCaseBody(String docId, String docNo, String vendorName, double amount,
                                  String vendorRisk, double taxRate, String submittedAt) {
        return """
                {"docType":"INVOICE","docId":"%s","docNo":"%s","title":"集成测试发票",
                 "applicantId":"u_emp_test","applicantName":"测试申请人","department":"采购部",
                 "amount":%s,"currency":"CNY","vendorId":"vnd_test_cloud",
                 "vendorName":"%s","vendorRiskLevel":"%s","attachmentCount":1,
                 "taxRate":%s,"submittedAt":"%s"}
                """.formatted(docId, docNo, amount, vendorName, vendorRisk, taxRate, submittedAt);
    }

    static String readId(MvcResult result) throws Exception {
        return new ObjectMapper().readTree(body(result)).path("data").path("id").asText();
    }

    static String readField(MvcResult result, String field) throws Exception {
        return new ObjectMapper().readTree(body(result)).path("data").path(field).asText();
    }

    static String readPath(MvcResult result, Object... path) throws Exception {
        var node = new ObjectMapper().readTree(body(result)).path("data");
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
