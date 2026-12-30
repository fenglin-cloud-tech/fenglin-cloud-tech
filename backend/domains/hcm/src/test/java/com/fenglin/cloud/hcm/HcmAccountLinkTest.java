package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 账号联动：入职创建 IAM 账号并绑定 employee_id，调岗同步组织归属，离职停用账号。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hcm_account_link;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class HcmAccountLinkTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void iamProperties(DynamicPropertyRegistry registry) {
        HcmIamStub.start();
        registry.add("fl.hcm.iam-base-url", HcmIamStub::baseUrl);
    }

    @Test
    void iamAccountFollowsOnboardTransferAndOffboard() throws Exception {
        HcmIamStub.reset();
        JsonNode created = perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_ADMIN",
                HcmTestSupport.ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"employeeNo":"EMP-T-201","name":"林琳","gender":"FEMALE",
                         "mobile":"13800008888","email":"linlin@fenglin.demo",
                         "departmentId":"dept_demo_hr","positionId":"pos_demo_hrbp",
                         "employmentType":"FULL_TIME","hireDate":"2026-12-21",
                         "probationMonths":3,"username":"linlin"}
                        """));
        JsonNode employee = created.path("data").path("employee");
        String employeeId = employee.path("id").asText();
        assertEquals("linlin", employee.path("iamAccount").path("username").asText());
        assertEquals("PENDING", employee.path("iamAccount").path("status").asText());

        List<String> provisionCalls = HcmIamStub.calls().stream()
                .filter(call -> call.startsWith("PROVISION|")).toList();
        assertEquals(1, provisionCalls.size());
        assertEquals("PROVISION|" + employeeId + "|linlin|dept_demo_hr|pos_demo_hrbp",
                provisionCalls.get(0));
        String iamUserId = employee.path("iamAccount").path("userId").asText();

        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/transfer"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"departmentId":"dept_demo_fin","positionId":"pos_demo_finance",
                                 "managerId":"emp_demo_008","effectiveDate":"2027-01-05"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.department.id").value("dept_demo_fin"));

        assertTrue(HcmIamStub.calls().contains(
                "ORG|" + iamUserId + "|dept_demo_fin|pos_demo_finance"), HcmIamStub.calls().toString());

        mockMvc.perform(as(post("/api/hcm/employees/" + employeeId + "/offboard"), "tnt_demo",
                        "HR_ADMIN", HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaveDate\":\"2027-02-28\",\"reason\":\"合同到期不续签\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.status").value("LEFT"))
                .andExpect(jsonPath("$.data.employee.iamAccount.status").value("DISABLED"));

        assertTrue(HcmIamStub.calls().contains("DISABLE|" + iamUserId),
                HcmIamStub.calls().toString());

        mockMvc.perform(as(get("/api/hcm/employees?keyword=林琳"), "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].status").value("LEFT"))
                .andExpect(jsonPath("$.data.items[0].iamAccount.status").value("DISABLED"));
    }

    private JsonNode perform(MockHttpServletRequestBuilder builder) throws Exception {
        String body = mockMvc.perform(builder).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
