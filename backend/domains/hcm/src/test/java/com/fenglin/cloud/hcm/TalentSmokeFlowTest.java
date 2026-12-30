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
import static com.fenglin.cloud.hcm.HcmTestSupport.asUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 人才域冒烟链路：
 * 招聘需求 → 候选人 → 面试 → Offer 审批 → 接受 → 转员工（入职 + IAM 开通）；
 * 绩效周期 → 自评 → 上级评 → 校准 → 关闭并生成结果。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:talent_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class TalentSmokeFlowTest {

    private static final String[] HR_PERMS = {"hcm:recruit:read", "hcm:recruit:write",
            "hcm:recruit:approve", "hcm:perf:read", "hcm:perf:write", "hcm:perf:close",
            "hcm:read", "hcm:employee:write"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void iamProperties(DynamicPropertyRegistry registry) {
        HcmIamStub.start();
        registry.add("fl.hcm.iam-base-url", HcmIamStub::baseUrl);
    }

    @Test
    void recruitmentToOnboardingAndPerformanceToClose() throws Exception {
        HcmIamStub.reset();
        // ---------------- 招聘 → Offer → 入职 ----------------
        String requisitionId = text(postJson("/api/hcm/recruit/requisitions", """
                {"requisitionNo":"REQ-SMOKE-001","title":"冒烟测试工程师",
                 "departmentId":"dept_demo_rd","positionId":"pos_demo_engineer","headcount":1}
                """), "data", "id");
        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"));

        String candidateId = text(postJson("/api/hcm/recruit/candidates", """
                {"requisitionId":"%s","name":"冒烟候选人","mobile":"13600001111",
                 "email":"smoke@example.com","source":"REFERRAL","expectedSalary":36000}
                """.formatted(requisitionId)), "data", "candidate", "id");
        for (String stage : new String[]{"SCREENING", "INTERVIEW"}) {
            mockMvc.perform(as(post("/api/hcm/recruit/candidates/" + candidateId + "/stage"),
                            "tnt_demo", "HR_ADMIN", HR_PERMS)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"stage\":\"" + stage + "\"}"))
                    .andExpect(status().isOk());
        }

        String interviewId = text(postJson(
                "/api/hcm/recruit/candidates/" + candidateId + "/interviews", """
                        {"roundName":"技术一面","interviewerEmployeeId":"emp_demo_004",
                         "scheduledAt":"2026-12-26T10:00:00","mode":"VIDEO"}
                        """), "data", "id");
        mockMvc.perform(as(post("/api/hcm/recruit/interviews/" + interviewId + "/feedback"),
                        "tnt_demo", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"技术能力符合岗位要求\",\"score\":88}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"));

        String offerId = text(postJson("/api/hcm/recruit/candidates/" + candidateId + "/offers", """
                {"baseSalary":35000,"bonus":70000,"currency":"CNY","expiresOn":"2026-12-31"}
                """), "data", "offers", 0, "id");
        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/approve"), "tnt_demo",
                        "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"冒烟审批通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/accept"), "tnt_demo",
                        "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        JsonNode converted = MAPPER.readTree(mockMvc.perform(as(
                        post("/api/hcm/recruit/candidates/" + candidateId + "/convert"),
                        "tnt_demo", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNo":"EMP-SMOKE-001","hireDate":"2027-01-05",
                                 "probationMonths":3,"username":"smokecandidate"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidate.stage").value("HIRED"))
                .andReturn().getResponse().getContentAsString());
        String employeeId = converted.path("data").path("candidate").path("employeeId").asText();
        assertTrue(employeeId.startsWith("emp_"));
        assertEquals("CLOSED", converted.path("data").path("requisition").path("status").asText(),
                "编制已满时招聘需求应自动关闭");
        assertTrue(HcmIamStub.calls().stream().anyMatch(call -> call.startsWith("PROVISION|")
                        && call.contains("smokecandidate")),
                "候选人转员工应开通 IAM 账号：" + HcmIamStub.calls());

        // ---------------- 绩效周期 → 自评 → 上级评 → 关闭 ----------------
        mockMvc.perform(asUser(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/reviews"),
                        "tnt_demo", "u_zhengshuang", "EMPLOYEE", "hcm:perf:read", "hcm:perf:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_010","reviewType":"SELF","score":86,
                                 "comment":"完成招聘运营支持工作","submit":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.grade").value("B"));

        mockMvc.perform(asUser(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/reviews"),
                        "tnt_demo", "u_hrmanager", "HR_MANAGER", "hcm:perf:read", "hcm:perf:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_010","reviewType":"MANAGER","score":90,
                                 "comment":"年度表现超出预期","submit":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewerEmployeeId").value("emp_demo_003"))
                .andExpect(jsonPath("$.data.grade").value("A"));

        mockMvc.perform(as(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/status"),
                        "tnt_demo", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CALIBRATION\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/status"),
                        "tnt_demo", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));

        JsonNode results = MAPPER.readTree(mockMvc.perform(as(
                        get("/api/hcm/performance/cycles/perf_cycle_demo_2026/results"),
                        "tnt_demo", "HR_ADMIN", HR_PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode target = null;
        for (JsonNode item : results.path("data")) {
            if ("emp_demo_010".equals(item.path("employeeId").asText())) {
                target = item;
            }
        }
        assertNotNull(target, "关闭后应生成郑爽的绩效结果");
        assertEquals(90, target.path("finalScore").asInt());
        assertEquals("A", target.path("grade").asText());
    }

    private JsonNode postJson(String uri, String body) throws Exception {
        String response = mockMvc.perform(as(post(uri), "tnt_demo", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private static String text(JsonNode node, Object... path) {
        JsonNode current = node;
        for (Object segment : path) {
            current = segment instanceof Integer index ? current.path(index)
                    : current.path((String) segment);
        }
        return current.asText();
    }
}
