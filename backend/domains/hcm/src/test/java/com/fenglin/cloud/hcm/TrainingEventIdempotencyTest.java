package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.hcm.event.TrainingTopics;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 培训事件幂等：重复完成班次或重复发放证书必须返回 409，
 * 同一业务动作只写入一条 Outbox 领域事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:training_event_idempotency;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class TrainingEventIdempotencyTest {

    private static final String[] PERMS = {"hcm:training:read", "hcm:training:write",
            "hcm:training:publish"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedSessionCompletionPublishesSingleEvent() throws Exception {
        mockMvc.perform(as(post("/api/hcm/training/sessions/ses_demo_003/status"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ONGOING\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/training/sessions/ses_demo_003/status"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/training/sessions/ses_demo_003/status"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isConflict());
        assertEquals(1, countOutbox(TrainingTopics.TRAINING_COMPLETED, "ses_demo_003"));
    }

    @Test
    void repeatedCertificateIssuancePublishesSingleEvent() throws Exception {
        String attempt = mockMvc.perform(as(post("/api/hcm/training/exams/exam_demo_001/attempts"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":\"emp_demo_006\",\"score\":90}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String attemptId = MAPPER.readTree(attempt).path("data").path("id").asText();

        String certificate = mockMvc.perform(as(post("/api/hcm/training/certificates"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attemptId\":\"" + attemptId + "\",\"reminderDays\":15}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String certificateId = MAPPER.readTree(certificate).path("data").path("id").asText();

        mockMvc.perform(as(post("/api/hcm/training/certificates"), "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attemptId\":\"" + attemptId + "\"}"))
                .andExpect(status().isConflict());

        assertEquals(1, countOutbox(TrainingTopics.CERTIFICATE_ISSUED, certificateId));
        Long distinct = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT id) FROM outbox_event WHERE topic = ?
                """, Long.class, TrainingTopics.CERTIFICATE_ISSUED);
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ?
                """, Long.class, TrainingTopics.CERTIFICATE_ISSUED);
        assertEquals(total, distinct, "同一证书发放事件不得重复写入 outbox");
    }

    private int countOutbox(String topic, String marker) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + marker + "%");
        return count == null ? 0 : count;
    }
}
