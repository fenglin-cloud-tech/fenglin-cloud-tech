package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 培训种子数据：课程与课件（引用协同办公知识文章）、内外部讲师、计划预算、
 * 已完成班次与签到、题库考试、证书到期、培训档案与合规完成率。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:training_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class TrainingSeedDataTest {

    private static final String[] PERMS = {"hcm:training:read"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void coursesAndMaterialsReferenceKnowledgeArticles() throws Exception {
        JsonNode courses = read("/api/hcm/training/courses");
        assertEquals(4, courses.path("data").path("total").asInt());

        JsonNode detail = read("/api/hcm/training/courses/crs_demo_001").path("data");
        assertEquals("kar_demo_006", detail.path("course").path("coverArticleId").asText());
        assertEquals(2, detail.path("materials").size());
        assertEquals("kar_demo_006", detail.path("materials").path(0).path("articleId").asText());
    }

    @Test
    void instructorsCoverInternalAndExternal() throws Exception {
        JsonNode instructors = read("/api/hcm/training/instructors").path("data");
        assertEquals(4, instructors.size());
        int internal = 0;
        int external = 0;
        for (JsonNode item : instructors) {
            if ("INTERNAL".equals(item.path("instructorType").asText())) {
                internal++;
                assertTrue(item.path("employeeId").asText().startsWith("emp_"));
            } else {
                external++;
                assertTrue(!item.path("organization").asText().isBlank());
            }
        }
        assertEquals(2, internal);
        assertEquals(2, external);
    }

    @Test
    void planBudgetSessionsAndExamAreSeeded() throws Exception {
        JsonNode plans = read("/api/hcm/training/plans");
        assertEquals(2, plans.path("data").path("total").asInt());
        JsonNode approved = read("/api/hcm/training/plans/plan_demo_2026").path("data");
        assertEquals("APPROVED", approved.path("status").asText());
        assertEquals(200000.0, approved.path("budgetAmount").asDouble());
        assertEquals(56000.0, approved.path("usedAmount").asDouble());
        assertEquals(28.0, approved.path("budgetUsageRate").asDouble());

        JsonNode sessions = read("/api/hcm/training/sessions");
        assertEquals(4, sessions.path("data").path("total").asInt());

        JsonNode exams = read("/api/hcm/training/exams?courseId=crs_demo_001")
                .path("data");
        assertEquals(1, exams.size());
        assertEquals(4, exams.path(0).path("questionCount").asInt());
        assertEquals(100, exams.path(0).path("totalScore").asInt());
        assertEquals("PUBLISHED", exams.path(0).path("status").asText());
    }

    @Test
    void certificatesIncludeExpiringOnes() throws Exception {
        JsonNode certificates = read("/api/hcm/training/certificates");
        assertEquals(5, certificates.path("data").path("total").asInt());

        JsonNode expiring = read("/api/hcm/training/certificates/expiring?days=3650")
                .path("data");
        boolean found = false;
        for (JsonNode item : expiring) {
            if ("cert_demo_001".equals(item.path("id").asText())) {
                found = true;
                assertEquals("2027-01-10", item.path("expiresOn").asText());
                assertEquals(30, item.path("reminderDays").asInt());
            }
        }
        assertTrue(found, "种子应包含 30 天内到期的证书");
    }

    @Test
    void recordsHoursAndComplianceRateAreSeeded() throws Exception {
        JsonNode records = read("/api/hcm/training/records?courseId=crs_demo_001");
        assertEquals(4, records.path("data").path("total").asInt());

        JsonNode hours = read("/api/hcm/training/stats/hours?employeeId=emp_demo_001")
                .path("data");
        assertEquals(4.0, hours.path("totalHours").asDouble());
        assertEquals(1, hours.path("items").path(0).path("certificates").asInt());

        JsonNode compliance = read("/api/hcm/training/compliance").path("data");
        assertEquals(2, compliance.path("items").size());
        assertEquals(66.7, compliance.path("overallRate").asDouble());
        JsonNode requirement = compliance.path("items").path(0);
        assertEquals(3, requirement.path("targetCount").asInt());
        assertEquals(2, requirement.path("completedCount").asInt());
        assertEquals(66.7, requirement.path("completionRate").asDouble());
    }

    private JsonNode read(String uri) throws Exception {
        String body = mockMvc.perform(as(get(uri), "tnt_demo", "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
