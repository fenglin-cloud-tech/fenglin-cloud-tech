package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 培训与学习冒烟链路：
 * 课程 → 培训计划（预算审批）→ 班次排课与开班 → 报名与审批 → 签到学时 → 考试 → 证书。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:training_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class TrainingSmokeFlowTest {

    private static final String[] PERMS = {"hcm:training:read", "hcm:training:write",
            "hcm:training:publish"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void courseToCertificateFlow() throws Exception {
        JsonNode course = postJson("/api/hcm/training/courses", """
                {"courseNo":"TRN-SMOKE-001","title":"冒烟培训课程","category":"TECHNICAL",
                 "deliveryMode":"ONSITE","provider":"INTERNAL","creditHours":4,
                 "description":"冒烟链路课程","targetAudience":"研发工程师",
                 "coverArticleId":"kar_demo_003"}
                """);
        String courseId = course.path("data").path("id").asText();
        assertEquals("DRAFT", course.path("data").path("status").asText());

        mockMvc.perform(as(post("/api/hcm/training/courses/" + courseId + "/publish"),
                        "tnt_demo", "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        JsonNode plan = postJson("/api/hcm/training/plans", """
                {"planNo":"PLAN-SMOKE-001","name":"冒烟年度培训计划","year":2027,
                 "periodStart":"2027-01-01","periodEnd":"2027-12-31",
                 "departmentId":"dept_demo_hr","ownerEmployeeId":"emp_demo_002",
                 "budgetAmount":50000,"currency":"CNY"}
                """);
        String planId = plan.path("data").path("id").asText();
        mockMvc.perform(as(post("/api/hcm/training/plans/" + planId + "/status"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUBMITTED\",\"comment\":\"提交预算审批\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/training/plans/" + planId + "/status"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"comment\":\"预算通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        JsonNode session = postJson("/api/hcm/training/sessions", """
                {"sessionNo":"SESS-SMOKE-001","planId":"%s","courseId":"%s",
                 "instructorId":"ins_demo_002","title":"冒烟培训班",
                 "startAt":"2027-03-01T09:00:00","endAt":"2027-03-01T17:00:00",
                 "location":"培训室 C","deliveryMode":"ONSITE","capacity":10,"costAmount":5000}
                """.formatted(planId, courseId));
        String sessionId = session.path("data").path("id").asText();

        mockMvc.perform(as(post("/api/hcm/training/sessions/" + sessionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OPEN\",\"note\":\"开放报名\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"));

        JsonNode enrollment = postJson("/api/hcm/training/enrollments", """
                {"sessionId":"%s","employeeId":"emp_demo_001"}
                """.formatted(sessionId));
        String enrollmentId = enrollment.path("data").path("id").asText();
        assertEquals("PENDING", enrollment.path("data").path("status").asText());

        mockMvc.perform(as(post("/api/hcm/training/enrollments/" + enrollmentId + "/approve"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"报名通过\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(as(post("/api/hcm/training/sessions/" + sessionId + "/attendance"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_001","status":"PRESENT","earnedHours":4,
                                 "checkInAt":"2027-03-01T08:55:00",
                                 "checkOutAt":"2027-03-01T17:05:00","remark":"全程参与"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PRESENT"))
                .andExpect(jsonPath("$.data.earnedHours").value(4.0));

        mockMvc.perform(as(post("/api/hcm/training/sessions/" + sessionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ONGOING\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/training/sessions/" + sessionId + "/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\",\"note\":\"培训结束\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        JsonNode exam = postJson("/api/hcm/training/exams", """
                {"courseId":"%s","sessionId":"%s","title":"冒烟结业考试",
                 "examType":"EXAM","passScore":60,"durationMinutes":45}
                """.formatted(courseId, sessionId));
        String examId = exam.path("data").path("id").asText();
        mockMvc.perform(as(post("/api/hcm/training/exams/" + examId + "/questions"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"questionType":"SINGLE","stem":"冒烟考试题目",
                                 "optionsJson":"[\\"A. 正确\\",\\"B. 错误\\"]","answer":"A","score":100}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/training/exams/" + examId + "/publish"), "tnt_demo",
                        "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.questionCount").value(1));

        JsonNode attempt = postJson("/api/hcm/training/exams/" + examId + "/attempts", """
                {"employeeId":"emp_demo_001","score":88,"enrollmentId":"%s",
                 "startedAt":"2027-03-01T15:00:00"}
                """.formatted(enrollmentId));
        String attemptId = attempt.path("data").path("id").asText();
        assertTrue(attempt.path("data").path("passed").asBoolean());

        JsonNode certificate = postJson("/api/hcm/training/certificates", """
                {"attemptId":"%s","issuer":"丰麟云创科技有限公司","expiresOn":"2028-03-01",
                 "reminderDays":30}
                """.formatted(attemptId));
        String certificateId = certificate.path("data").path("id").asText();
        assertTrue(certificate.path("data").path("certificateNo").asText().startsWith("CERT-"));
        assertEquals("ISSUED", certificate.path("data").path("status").asText());

        String records = mockMvc.perform(as(get("/api/hcm/training/records")
                        .param("employeeId", "emp_demo_001")
                        .param("courseId", courseId), "tnt_demo", "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].completionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.items[0].earnedHours").value(4.0))
                .andExpect(jsonPath("$.data.items[0].finalScore").value(88.0))
                .andExpect(jsonPath("$.data.items[0].passed").value(true))
                .andReturn().getResponse().getContentAsString();
        assertEquals(certificateId, MAPPER.readTree(records).path("data").path("items").path(0)
                .path("certificateId").asText());

        assertEquals(1, countOutbox(TrainingTopics.TRAINING_COMPLETED, sessionId));
        assertEquals(1, countOutbox(TrainingTopics.CERTIFICATE_ISSUED, certificateId));
    }

    private JsonNode postJson(String uri, String body) throws Exception {
        String response = mockMvc.perform(as(post(uri), "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(response);
    }

    private int countOutbox(String topic, String marker) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + marker + "%");
        return count == null ? 0 : count;
    }
}
