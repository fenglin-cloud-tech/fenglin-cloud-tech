package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 招聘状态机：招聘需求 DRAFT/OPEN/PAUSED/CLOSED 与候选人阶段推进、面试安排与反馈。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recruit_state;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class RecruitStateMachineTest {

    private static final String[] PERMS = {"hcm:recruit:read", "hcm:recruit:write",
            "hcm:recruit:approve"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void requisitionFollowsStateMachine() throws Exception {
        JsonNode created = perform(post("/api/hcm/recruit/requisitions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"requisitionNo":"REQ-T-101","title":"测试工程师","departmentId":"dept_demo_rd",
                         "positionId":"pos_demo_engineer","headcount":2,"employmentType":"FULL_TIME"}
                        """));
        String requisitionId = created.path("data").path("id").asText();
        assertEquals("DRAFT", created.path("data").path("status").asText());

        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.openedAt").isNotEmpty());

        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));

        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAUSED"));

        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"));

        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.closedAt").isNotEmpty());

        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void candidateStageAdvancesAndRejects() throws Exception {
        JsonNode created = perform(post("/api/hcm/recruit/candidates")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"requisitionId":"rq_demo_001","name":"状态机候选人","mobile":"13700009999",
                         "email":"state@example.com","source":"REFERRAL","expectedSalary":33000}
                        """));
        String candidateId = created.path("data").path("candidate").path("id").asText();
        assertEquals("NEW", created.path("data").path("candidate").path("stage").asText());

        mockMvc.perform(as(post("/api/hcm/recruit/candidates/" + candidateId + "/stage"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"HIRED\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/hcm/recruit/candidates/" + candidateId + "/stage"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"SCREENING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidate.stage").value("SCREENING"));

        mockMvc.perform(as(post("/api/hcm/recruit/candidates/" + candidateId + "/stage"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"INTERVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidate.stage").value("INTERVIEW"));

        mockMvc.perform(as(post("/api/hcm/recruit/candidates/" + candidateId + "/stage"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"REJECTED\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/hcm/recruit/candidates/" + candidateId + "/stage"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"REJECTED\",\"reason\":\"岗位匹配度不足\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidate.stage").value("REJECTED"))
                .andExpect(jsonPath("$.data.candidate.rejectReason").value("岗位匹配度不足"));
    }

    @Test
    void interviewSchedulingRequiresInterviewStageAndSingleFeedback() throws Exception {
        mockMvc.perform(as(post("/api/hcm/recruit/candidates/cand_demo_002/interviews"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduledAt\":\"2026-12-28T10:00:00\"}"))
                .andExpect(status().isConflict());

        JsonNode interview = perform(post("/api/hcm/recruit/candidates/cand_demo_003/interviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"roundName":"技术三面","interviewerEmployeeId":"emp_demo_004",
                         "scheduledAt":"2026-12-28T10:00:00","durationMinutes":45,"mode":"VIDEO"}
                        """));
        String interviewId = interview.path("data").path("id").asText();
        assertEquals("SCHEDULED", interview.path("data").path("status").asText());

        mockMvc.perform(as(post("/api/hcm/recruit/interviews/" + interviewId + "/feedback"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"技术深度符合预期\",\"score\":90}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DONE"))
                .andExpect(jsonPath("$.data.score").value(90));

        mockMvc.perform(as(post("/api/hcm/recruit/interviews/" + interviewId + "/feedback"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"重复提交\",\"score\":80}"))
                .andExpect(status().isConflict());

        JsonNode interviews = read(get("/api/hcm/recruit/candidates/cand_demo_003/interviews"));
        assertEquals(3, interviews.path("data").size());
    }

    @Test
    void candidateListFiltersByStage() throws Exception {
        JsonNode page = read(get("/api/hcm/recruit/candidates?stage=INTERVIEW&page=1&size=20"));
        assertTrue(page.path("data").path("total").asInt() >= 1);
        for (JsonNode item : page.path("data").path("items")) {
            assertEquals("INTERVIEW", item.path("stage").asText());
        }
    }

    private JsonNode perform(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
                                     builder) throws Exception {
        String body = mockMvc.perform(as(builder, "tnt_demo", "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }

    private JsonNode read(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
                                  builder) throws Exception {
        String body = mockMvc.perform(as(builder, "tnt_demo", "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
