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

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 候选人转员工：复用 HCM 入职流程创建员工档案、开通 IAM 账号，并回填招聘需求到岗人数。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recruit_convert;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class RecruitConversionTest {

    private static final String[] PERMS = {"hcm:recruit:read", "hcm:recruit:write",
            "hcm:recruit:approve", "hcm:read", "hcm:employee:write"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void iamProperties(DynamicPropertyRegistry registry) {
        HcmIamStub.start();
        registry.add("fl.hcm.iam-base-url", HcmIamStub::baseUrl);
    }

    @Test
    void acceptedCandidateConvertsToEmployeeWithIamAccount() throws Exception {
        HcmIamStub.reset();
        mockMvc.perform(as(post("/api/hcm/recruit/offers/offer_demo_001/accept"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        String body = mockMvc.perform(as(post("/api/hcm/recruit/candidates/cand_demo_007/convert"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNo":"EMP-CONV-001","managerId":"emp_demo_003",
                                 "hireDate":"2027-01-05","probationMonths":3,
                                 "username":"gaoxiang"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidate.stage").value("HIRED"))
                .andExpect(jsonPath("$.data.candidate.employeeId").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        JsonNode converted = MAPPER.readTree(body);
        String employeeId = converted.path("data").path("candidate").path("employeeId").asText();
        assertTrue(employeeId.startsWith("emp_"));
        assertEquals(1, converted.path("data").path("requisition").path("filledCount").asInt());

        assertTrue(HcmIamStub.calls().stream().anyMatch(call -> call.startsWith("PROVISION|")
                        && call.contains("gaoxiang")),
                "候选人转员工必须开通 IAM 账号：" + HcmIamStub.calls());

        mockMvc.perform(as(get("/api/hcm/employees/" + employeeId), "tnt_demo", "HR_ADMIN",
                        PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.name").value("高翔"))
                .andExpect(jsonPath("$.data.employee.department.id").value("dept_demo_hr"))
                .andExpect(jsonPath("$.data.employee.iamAccount.userId").isNotEmpty());

        mockMvc.perform(as(post("/api/hcm/recruit/candidates/cand_demo_007/convert"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    void convertRequiresAcceptedOffer() throws Exception {
        mockMvc.perform(as(post("/api/hcm/recruit/candidates/cand_demo_003/convert"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeNo\":\"EMP-CONV-002\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));
        assertTrue(HcmIamStub.calls().stream().noneMatch(call -> call.contains("EMP-CONV-002")));
    }
}
