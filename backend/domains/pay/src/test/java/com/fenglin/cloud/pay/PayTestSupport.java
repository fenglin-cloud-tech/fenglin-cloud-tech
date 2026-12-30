package com.fenglin.cloud.pay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 薪酬测试辅助：模拟网关注入的受信身份头，并提供常用请求与金额断言。
 */
final class PayTestSupport {

    static final String ALL_PERMISSIONS = "pay:read,pay:salary:write,pay:payroll:run,"
            + "pay:payroll:approve,pay:payslip:read,pay:tax:read";
    static final String VIEW_PERMISSIONS = "pay:read,pay:payslip:read,pay:tax:read";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private PayTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "薪酬测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", permissions);
    }

    static JsonNode read(MockMvc mockMvc, MockHttpServletRequestBuilder builder, String body)
            throws Exception {
        return read(mockMvc, "tnt_demo", "u_pay", "HR_ADMIN", ALL_PERMISSIONS, builder, body);
    }

    static JsonNode read(MockMvc mockMvc, String tenantId, String userId, String role,
                         String permissions, MockHttpServletRequestBuilder builder, String body)
            throws Exception {
        MockHttpServletRequestBuilder request = as(builder, tenantId, userId, role, permissions);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }

    static void expectError(MockMvc mockMvc, MockHttpServletRequestBuilder builder, String body,
                            int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = as(builder, "tnt_demo", "u_pay", "HR_ADMIN",
                ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        mockMvc.perform(request).andExpect(status().is(expectedStatus));
    }

    static JsonNode createBatch(MockMvc mockMvc, String periodNo) throws Exception {
        return read(mockMvc, post("/api/pay/payroll/batches"),
                "{\"periodNo\":\"" + periodNo + "\",\"remark\":\"测试算薪\"}");
    }

    static JsonNode calculate(MockMvc mockMvc, String batchId) throws Exception {
        return read(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/calculate"), null);
    }

    static JsonNode submit(MockMvc mockMvc, String batchId) throws Exception {
        return read(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/submit"),
                "{\"comment\":\"提交审批\"}");
    }

    static JsonNode approve(MockMvc mockMvc, String batchId) throws Exception {
        return read(mockMvc, post("/api/pay/payroll/batches/" + batchId + "/approve"),
                "{\"decision\":\"APPROVE\",\"comment\":\"同意发放\"}");
    }

    static JsonNode itemOf(JsonNode items, String employeeId) {
        for (JsonNode item : items) {
            if (employeeId.equals(item.path("employeeId").asText())) {
                return item;
            }
        }
        throw new AssertionError("工资表缺少员工：" + employeeId);
    }

    static JsonNode slipOf(JsonNode items, String employeeId) {
        for (JsonNode item : items) {
            if (employeeId.equals(item.path("employeeId").asText())) {
                return item;
            }
        }
        throw new AssertionError("工资条缺少员工：" + employeeId);
    }

    static void assertAmount(String expected, JsonNode actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual.decimalValue()),
                "期望 " + expected + "，实际 " + actual.asText());
    }

    static JsonNode batchDetail(MockMvc mockMvc, String batchId) throws Exception {
        return read(mockMvc, get("/api/pay/payroll/batches/" + batchId), null);
    }
}
