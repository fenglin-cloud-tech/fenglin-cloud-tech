package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.hcm.event.PerfTopics;
import com.fenglin.cloud.hcm.event.RecruitTopics;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 招聘与绩效事件幂等：重复的状态流转不得重复写入 Outbox，同一业务动作只发布一条领域事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:talent_event_idempotency;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class TalentEventIdempotencyTest {

    private static final String[] PERMS = {"hcm:recruit:read", "hcm:recruit:write",
            "hcm:recruit:approve", "hcm:perf:read", "hcm:perf:write", "hcm:perf:close"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedTalentActionsPublishSingleEvent() throws Exception {
        String requisition = mockMvc.perform(as(post("/api/hcm/recruit/requisitions"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requisitionNo":"REQ-IDEM-001","title":"幂等验证岗位",
                                 "departmentId":"dept_demo_rd","positionId":"pos_demo_engineer",
                                 "headcount":1}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String requisitionId = MAPPER.readTree(requisition).path("data").path("id").asText();
        String openBody = "{\"status\":\"OPEN\"}";
        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(openBody))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/recruit/requisitions/" + requisitionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(openBody))
                .andExpect(status().isConflict());
        assertEquals(1, count(RecruitTopics.REQUISITION_OPENED, "REQ-IDEM-001"));

        mockMvc.perform(as(post("/api/hcm/recruit/offers/offer_demo_001/accept"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/recruit/offers/offer_demo_001/accept"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, count(RecruitTopics.OFFER_ACCEPTED, "offer_demo_001"));

        String cycleId = "perf_cycle_demo_2026";
        mockMvc.perform(as(post("/api/hcm/performance/cycles/" + cycleId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CALIBRATION\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/performance/cycles/" + cycleId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/performance/cycles/" + cycleId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isConflict());
        assertEquals(1, count(PerfTopics.CYCLE_CLOSED, cycleId));

        Long distinct = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT id) FROM outbox_event WHERE topic = ?
                """, Long.class, PerfTopics.CYCLE_CLOSED);
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ?
                """, Long.class, PerfTopics.CYCLE_CLOSED);
        assertEquals(total, distinct, "同一绩效关闭事件不得重复写入 outbox");
    }

    private int count(String topic, String marker) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + marker + "%");
        return count == null ? 0 : count;
    }
}
