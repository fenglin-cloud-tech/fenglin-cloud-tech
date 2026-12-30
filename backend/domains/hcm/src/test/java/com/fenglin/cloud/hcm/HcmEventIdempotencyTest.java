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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：重复或重试的入转调离请求不得重复写入事件，同一业务动作只发布一条领域事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hcm_event_idempotency;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class HcmEventIdempotencyTest {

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
    void repeatedLifecycleActionsPublishSingleEvent() throws Exception {
        HcmIamStub.reset();
        String onboardBody = """
                {"employeeNo":"EMP-T-401","name":"幂等验证","departmentId":"dept_demo_hr",
                 "positionId":"pos_demo_hrbp","managerId":"emp_demo_003","hireDate":"2026-12-23",
                 "probationMonths":3,"username":"idem"}
                """;
        JsonNode created = perform(post("/api/hcm/employees")
                .contentType(MediaType.APPLICATION_JSON).content(onboardBody));
        String employeeId = created.path("data").path("employee").path("id").asText();

        mockMvc.perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(onboardBody))
                .andExpect(status().isConflict());
        assertEquals(1, count(HcmTopics.EMPLOYEE_ONBOARDED, "EMP-T-401"));

        String regularize = "{\"effectiveDate\":\"2027-03-23\"}";
        perform(post("/api/hcm/employees/" + employeeId + "/regularize")
                .contentType(MediaType.APPLICATION_JSON).content(regularize));
        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/regularize"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regularize))
                .andExpect(status().isConflict());
        assertEquals(1, count(HcmTopics.EMPLOYEE_CHANGED, "EMP-T-401"));

        String transfer = """
                {"departmentId":"dept_demo_fin","positionId":"pos_demo_finance",
                 "managerId":"emp_demo_008","effectiveDate":"2027-04-01"}
                """;
        perform(post("/api/hcm/employees/" + employeeId + "/transfer")
                .contentType(MediaType.APPLICATION_JSON).content(transfer));
        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/transfer"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transfer))
                .andExpect(status().isConflict());
        assertEquals(2, count(HcmTopics.EMPLOYEE_CHANGED, "EMP-T-401"));

        String offboard = "{\"leaveDate\":\"2027-05-31\",\"reason\":\"个人原因\"}";
        perform(post("/api/hcm/employees/" + employeeId + "/offboard")
                .contentType(MediaType.APPLICATION_JSON).content(offboard));
        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/offboard"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(offboard))
                .andExpect(status().isConflict());
        assertEquals(1, count(HcmTopics.EMPLOYEE_OFFBOARDED, "EMP-T-401"));

        Long distinct = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT id) FROM outbox_event WHERE topic = ?
                """, Long.class, HcmTopics.EMPLOYEE_CHANGED);
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ?
                """, Long.class, HcmTopics.EMPLOYEE_CHANGED);
        assertEquals(total, distinct, "同一事件不得重复写入 outbox");
    }

    private JsonNode perform(MockHttpServletRequestBuilder
                                     builder) throws Exception {
        String body = mockMvc.perform(as(builder, "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }

    private int count(String topic, String employeeNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%\"employeeNo\":\"" + employeeNo + "\"%");
        return count == null ? 0 : count;
    }
}
