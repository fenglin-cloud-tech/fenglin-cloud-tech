package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.hcm.event.HcmTopics;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 入转调离主链：入职开通 IAM 账号、转正、调岗同步组织、离职停用账号并沉淀时间线与领域事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hcm_lifecycle;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class HcmEmployeeLifecycleTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void iamProperties(DynamicPropertyRegistry registry) {
        HcmIamStub.start();
        registry.add("fl.hcm.iam-base-url", HcmIamStub::baseUrl);
    }

    @Test
    void onboardRegularizeTransferOffboard() throws Exception {
        HcmIamStub.reset();
        JsonNode onboarded = perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_ADMIN",
                HcmTestSupport.ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(onboardBody("EMP-T-101", "陈晨", "dept_demo_hr", "pos_demo_hrbp",
                        "emp_demo_003", "chenchen")));
        String employeeId = onboarded.path("data").path("employee").path("id").asText();
        assertTrue(employeeId.startsWith("emp_"), employeeId);
        assertEquals("PROBATION", onboarded.path("data").path("employee").path("status").asText());
        assertEquals("PENDING",
                onboarded.path("data").path("employee").path("iamAccount").path("status").asText());
        assertEquals("chenchen",
                onboarded.path("data").path("employee").path("iamAccount").path("username").asText());
        assertEquals(1, eventCount(HcmTopics.EMPLOYEE_ONBOARDED, "EMP-T-101"));
        assertTrue(HcmIamStub.calls().get(0).startsWith("PROVISION|" + employeeId + "|chenchen|"));

        mockMvc.perform(as(get("/api/hcm/employees/" + employeeId + "/timeline"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].eventType").value("ONBOARDED"));

        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/regularize"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"effectiveDate\":\"2027-03-20\",\"remark\":\"试用期考核通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.employee.regularizationDate").value("2027-03-20"));
        assertEquals(1, eventCount(HcmTopics.EMPLOYEE_CHANGED, "EMP-T-101"));

        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/transfer"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"departmentId":"dept_demo_fin","positionId":"pos_demo_finance",
                                 "managerId":"emp_demo_008","effectiveDate":"2027-04-01",
                                 "remark":"财务共享中心组建"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.department.id").value("dept_demo_fin"))
                .andExpect(jsonPath("$.data.employee.position.id").value("pos_demo_finance"))
                .andExpect(jsonPath("$.data.employee.manager.id").value("emp_demo_008"));
        assertEquals(2, eventCount(HcmTopics.EMPLOYEE_CHANGED, "EMP-T-101"));
        assertTrue(HcmIamStub.calls().stream()
                .anyMatch(call -> call.startsWith("ORG|") && call.contains("dept_demo_fin")
                        && call.contains("pos_demo_finance")));

        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/offboard"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaveDate\":\"2027-06-30\",\"reason\":\"个人发展原因\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.status").value("LEFT"))
                .andExpect(jsonPath("$.data.employee.iamAccount.status").value("DISABLED"));
        assertEquals(1, eventCount(HcmTopics.EMPLOYEE_OFFBOARDED, "EMP-T-101"));
        assertTrue(HcmIamStub.calls().stream().anyMatch(call -> call.startsWith("DISABLE|")));

        mockMvc.perform(as(get("/api/hcm/employees/" + employeeId + "/timeline"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(4))
                .andExpect(jsonPath("$.data.items[0].eventType").value("OFFBOARDED"))
                .andExpect(jsonPath("$.data.items[1].eventType").value("TRANSFERRED"))
                .andExpect(jsonPath("$.data.items[2].eventType").value("REGULARIZED"))
                .andExpect(jsonPath("$.data.items[3].eventType").value("ONBOARDED"));

        mockMvc.perform(as(get("/api/hcm/employees/" + employeeId), "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.leaveReason").value("个人发展原因"));
    }

    @Test
    void duplicateOnboardingIsRejectedAndPublishesOnce() throws Exception {
        HcmIamStub.reset();
        String body = onboardBody("EMP-T-102", "周舟", "dept_demo_hr", "pos_demo_hrbp",
                "emp_demo_003", "zhouzhou");
        mockMvc.perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));
        assertEquals(1, eventCount(HcmTopics.EMPLOYEE_ONBOARDED, "EMP-T-102"));
    }

    private JsonNode perform(MockHttpServletRequestBuilder builder) throws Exception {
        String body = mockMvc.perform(builder).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }

    private int eventCount(String topic, String employeeNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%\"employeeNo\":\"" + employeeNo + "\"%");
        return count == null ? 0 : count;
    }

    private static String onboardBody(String employeeNo, String name, String departmentId,
                                      String positionId, String managerId, String username) {
        return """
                {"employeeNo":"%s","name":"%s","gender":"FEMALE","mobile":"13800009999",
                 "email":"%s@fenglin.demo","idCardNo":"310101199501019999","birthDate":"1995-01-01",
                 "departmentId":"%s","positionId":"%s","managerId":"%s","employmentType":"FULL_TIME",
                 "hireDate":"2026-12-20","probationMonths":3,"username":"%s"}
                """.formatted(employeeNo, name, username, departmentId, positionId, managerId,
                username);
    }
}
