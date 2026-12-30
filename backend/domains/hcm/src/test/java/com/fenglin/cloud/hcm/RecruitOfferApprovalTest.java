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
import static com.fenglin.cloud.hcm.HcmTestSupport.asUser;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Offer 审批：待审批 → 通过/驳回，已通过 → 接受/拒绝；重复操作返回冲突。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recruit_offer;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class RecruitOfferApprovalTest {

    private static final String[] PERMS = {"hcm:recruit:read", "hcm:recruit:write",
            "hcm:recruit:approve"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void approveAndAcceptOffer() throws Exception {
        String candidateId = createInterviewCandidate("REQ-OFFER-APPROVE", "审批候选人");
        String offerId = createOffer(candidateId);

        mockMvc.perform(asUser(post("/api/hcm/recruit/offers/" + offerId + "/approve"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"薪资在预算内\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.approverEmployeeId").value("emp_demo_002"))
                .andExpect(jsonPath("$.data.approvalComment").value("薪资在预算内"));

        mockMvc.perform(asUser(post("/api/hcm/recruit/offers/" + offerId + "/approve"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"重复审批\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/accept"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acceptedAt\":\"2026-12-19T10:00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.acceptedAt").isNotEmpty());

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/accept"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/hcm/recruit/offers/offer_demo_003/approve"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectRequiresReasonAndOnlyPendingOffer() throws Exception {
        String candidateId = createInterviewCandidate("REQ-OFFER-REJECT", "驳回候选人");
        String offerId = createOffer(candidateId);

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/reject"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/reject"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"定薪超出编制预算\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/accept"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    void acceptRequiresApprovedOfferAndDeclineRequiresReason() throws Exception {
        String candidateId = createInterviewCandidate("REQ-OFFER-DECLINE", "拒绝候选人");
        String offerId = createOffer(candidateId);

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/accept"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/approve"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/decline"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/hcm/recruit/offers/" + offerId + "/decline"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"候选人选择其他机会\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DECLINED"))
                .andExpect(jsonPath("$.data.declineReason").value("候选人选择其他机会"));
    }

    @Test
    void offerListExposesLifecycleStatus() throws Exception {
        JsonNode page = MAPPER.readTree(mockMvc.perform(as(get("/api/hcm/recruit/offers"),
                        "tnt_demo", "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertTrue(page.path("data").path("total").asInt() >= 4);
    }

    private String createInterviewCandidate(String requisitionNo, String name) throws Exception {
        JsonNode requisition = MAPPER.readTree(mockMvc.perform(as(
                        post("/api/hcm/recruit/requisitions"), "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requisitionNo":"%s","title":"Offer 测试岗位",
                                 "departmentId":"dept_demo_rd","positionId":"pos_demo_engineer",
                                 "headcount":1}
                                """.formatted(requisitionNo)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String requisitionId = requisition.path("data").path("id").asText();
        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isOk());
        JsonNode candidate = MAPPER.readTree(mockMvc.perform(as(
                        post("/api/hcm/recruit/candidates"), "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requisitionId":"%s","name":"%s","source":"REFERRAL"}
                                """.formatted(requisitionId, name)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String candidateId = candidate.path("data").path("candidate").path("id").asText();
        for (String stage : new String[]{"SCREENING", "INTERVIEW"}) {
            mockMvc.perform(as(post("/api/hcm/recruit/candidates/" + candidateId + "/stage"),
                            "tnt_demo", "HR_ADMIN", PERMS)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"stage\":\"" + stage + "\"}"))
                    .andExpect(status().isOk());
        }
        return candidateId;
    }

    private String createOffer(String candidateId) throws Exception {
        JsonNode offer = MAPPER.readTree(mockMvc.perform(as(
                        post("/api/hcm/recruit/candidates/" + candidateId + "/offers"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseSalary\":30000,\"bonus\":30000,\"currency\":\"CNY\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        return offer.path("data").path("offers").get(0).path("id").asText();
    }
}
