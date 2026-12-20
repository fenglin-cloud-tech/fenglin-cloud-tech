package com.fenglin.cloud.pm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 项目域测试用身份头与 JSON 构造器：字段与 pm.yaml 契约保持一致。
 */
final class PmTestSupport {

    static final String ALL_PERMISSIONS = "pm:project:read,pm:project:write,pm:project:approve,"
            + "pm:task:write,pm:timesheet:read,pm:timesheet:write,pm:timesheet:approve,"
            + "pm:cost:write,pm:revenue:write";

    private PmTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String tenantId,
                                            String userId, String role, String... permissions) {
        return builder
                .header("X-FL-User", userId)
                .header("X-FL-User-Name", "项目域测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
    }

    static String projectBody(String name, String contractAmount, String budgetAmount,
                              String revenueMethod) {
        return """
                {"name":"%s","projectType":"CUSTOMER","customerId":"acc_demo_001",
                 "customerName":"华东智造集团有限公司","managerId":"u_test_pm",
                 "managerName":"测试项目经理","department":"研发交付部","priority":"HIGH",
                 "plannedStart":"2027-01-01","plannedEnd":"2027-09-30",
                 "contractAmount":%s,"budgetAmount":%s,"defaultHourlyRate":260.00,
                 "revenueMethod":"%s","description":"项目域集成测试项目"}
                """.formatted(name, contractAmount, budgetAmount, revenueMethod);
    }

    static String charterBody(String status) {
        return """
                {"background":"现状系统割裂","objectives":"统一平台","scope":"一期交付",
                 "deliverables":"平台一套","successCriteria":"验收通过","assumptions":"网络就绪",
                 "constraints":"预算 90 万","status":"%s"}
                """.formatted(status);
    }

    static String wbsBody(String code, String name, String parentId) {
        return """
                {"code":"%s","name":"%s","parentId":%s,"weight":0.25,"description":"测试 WBS"}
                """.formatted(code, name, nullable(parentId));
    }

    static String taskBody(String name, String wbsId, String estimatedHours) {
        return """
                {"wbsId":%s,"name":"%s","assigneeId":"u_test_dev","assigneeName":"测试开发",
                 "priority":"HIGH","plannedStart":"2027-01-05","plannedEnd":"2027-02-28",
                 "estimatedHours":%s,"description":"测试任务"}
                """.formatted(nullable(wbsId), name, estimatedHours);
    }

    static String milestoneBody(String name, String plannedDate, String revenueAmount) {
        return """
                {"name":"%s","plannedDate":"%s","weight":0.5,"revenueAmount":%s,
                 "description":"测试里程碑"}
                """.formatted(name, plannedDate, revenueAmount);
    }

    static String timesheetBody(String projectId, String weekStart, String taskId, String hours) {
        return """
                {"projectId":"%s","userId":"u_test_dev","userName":"测试开发",
                 "weekStart":"%s","remark":"测试工时",
                 "entries":[{"taskId":%s,"workDate":"%s","hours":%s,"hourlyRate":260.00,
                 "workContent":"测试工时填报","billable":true}]}
                """.formatted(projectId, weekStart, nullable(taskId), weekStart, hours);
    }

    static String costBody(String costType, String amount) {
        return """
                {"costType":"%s","amount":%s,"incurredOn":"2027-02-10",
                 "vendor":"测试供应商","description":"测试成本"}
                """.formatted(costType, amount);
    }

    static String milestoneRevenueBody(String milestoneId, String amount) {
        return """
                {"method":"MILESTONE","milestoneId":"%s","amount":%s,
                 "recognizedOn":"2027-03-01","remark":"测试里程碑收入"}
                """.formatted(milestoneId, amount);
    }

    static String percentageRevenueBody(String percent) {
        return """
                {"method":"PERCENTAGE","percent":%s,"recognizedOn":"2027-03-01",
                 "remark":"测试完工百分比收入"}
                """.formatted(percent);
    }

    static String invoicePlanBody(String name, String amount) {
        return """
                {"name":"%s","amount":%s,"planDate":"2027-03-31","remark":"测试开票计划"}
                """.formatted(name, amount);
    }

    static String actionBody(String reason) {
        return """
                {"comment":"测试审批意见","reason":"%s"}
                """.formatted(reason);
    }

    static String readId(MvcResult result) throws Exception {
        return new ObjectMapper().readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asText();
    }

    static String readField(MvcResult result, String field) throws Exception {
        return new ObjectMapper().readTree(result.getResponse().getContentAsString())
                .path("data").path(field).asText();
    }

    static String readPath(MvcResult result, Object... path) throws Exception {
        var node = new ObjectMapper().readTree(result.getResponse().getContentAsString())
                .path("data");
        for (Object segment : path) {
            node = segment instanceof Integer index ? node.path(index)
                    : node.path(String.valueOf(segment));
        }
        return node.asText();
    }

    private static String nullable(String value) {
        return value == null ? "null" : '"' + value + '"';
    }
}
