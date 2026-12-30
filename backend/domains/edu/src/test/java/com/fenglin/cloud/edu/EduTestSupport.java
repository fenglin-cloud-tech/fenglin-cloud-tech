package com.fenglin.cloud.edu;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.edu.service.EduSupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 教育域测试支撑：统一身份头、幂等键与「计划→报名→录取→缴费确认→报到」全链路构造。
 */
final class EduTestSupport {

    static final String TENANT = "tnt_edu";
    static final String CAMPUS = "cmp_main";
    static final String CAMPUS_OTHER = "cmp_other";
    static final String DEPT = "dep_info";
    static final String MAJOR = "510201";
    static final String LEVEL = "HIGHER_VOCATIONAL";

    static final String ALL_PERMISSIONS = String.join(",",
            "edu:admission:read", "edu:admission:write", "edu:admission:offer",
            "edu:admission:confirm",
            "edu:student:read", "edu:student:write", "edu:student:status",
            "edu:academic:read", "edu:academic:write", "edu:academic:schedule",
            "edu:academic:exam",
            "fin:education:read", "fin:education:write", "fin:education:bill",
            "fin:education:refund",
            "edu.admission.write", "edu.student.read", "edu.academic.read", "edu.tuition.read");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private EduTestSupport() {
    }

    // ---------------------------------------------------------------- 身份头

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String user,
                                            String role, String campus, String... permissions) {
        MockHttpServletRequestBuilder result = builder
                .header("X-FL-User", user)
                .header("X-FL-User-Name", "教育域测试用户")
                .header("X-FL-Tenant", TENANT)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
        if (campus != null) {
            result = result.header("X-FL-Campus", campus);
        }
        return result;
    }

    static MockHttpServletRequestBuilder asAll(MockHttpServletRequestBuilder builder) {
        return as(builder, "u_edu_admin", "TENANT_ADMIN", CAMPUS, ALL_PERMISSIONS.split(","));
    }

    static String idem() {
        return UUID.randomUUID().toString();
    }

    // ---------------------------------------------------------------- 学期

    static String currentTerm() {
        LocalDate today = LocalDate.now(EduSupport.ZONE);
        return EduSupport.termOf(today);
    }

    static String currentSchoolYear() {
        return EduSupport.schoolYearOfTerm(currentTerm());
    }

    // ---------------------------------------------------------------- 请求体

    static String planBody(int planCount, String majorCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("schoolYear", currentSchoolYear());
        body.put("batchCode", "FALL");
        body.put("campusId", CAMPUS);
        body.put("departmentId", DEPT);
        body.put("majorCode", majorCode);
        body.put("majorName", "大数据技术");
        body.put("level", LEVEL);
        body.put("planCount", planCount);
        body.put("feeStandardItemId", "fee_std_" + majorCode);
        body.put("depositAmount", 1000);
        body.put("applicationStartAt", Instant.now().minus(7, ChronoUnit.DAYS).toString());
        body.put("applicationEndAt", Instant.now().plus(7, ChronoUnit.DAYS).toString());
        body.put("examRequired", false);
        return json(body);
    }

    static String applicationBody(String planId, String name, String idCard, String majorCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("planId", planId);
        body.put("applicantName", name);
        body.put("idCard", idCard);
        body.put("gender", "MALE");
        body.put("birthDate", "2008-05-01");
        body.put("phone", "13800001234");
        body.put("guardianName", "测试家长");
        body.put("guardianPhone", "13800005678");
        body.put("channel", "ONLINE");
        body.put("firstChoiceMajor", majorCode);
        return json(body);
    }

    static String studentBody(String name, String idCard, String majorCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("gender", "MALE");
        body.put("birthDate", "2008-05-01");
        body.put("idCard", idCard);
        body.put("phone", "13800009999");
        body.put("campusId", CAMPUS);
        body.put("departmentId", DEPT);
        body.put("majorCode", majorCode);
        body.put("majorName", "大数据技术");
        body.put("grade", String.valueOf(LocalDate.now().getYear()));
        body.put("level", LEVEL);
        body.put("studyForm", "FULL_TIME");
        body.put("enrollmentDate", LocalDate.now().withMonth(9).withDayOfMonth(1).toString());
        body.put("sourceType", "OFFLINE");
        return json(body);
    }

    // ---------------------------------------------------------------- 调用

    static MvcResult postOk(MockMvc mockMvc, String url, String body) throws Exception {
        MvcResult result = mockMvc.perform(asAll(post(url).contentType("application/json")
                .content(body).header("Idempotency-Key", idem()))).andReturn();
        assertOk(result, url);
        return result;
    }

    static void assertOk(MvcResult result, String url) {
        if (result.getResponse().getStatus() != 200) {
            throw new AssertionError(url + " 期望 200，实际 " + result.getResponse().getStatus()
                    + "，响应：" + body(result));
        }
    }

    static String body(MvcResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException ex) {
            return "";
        }
    }

    static String createPublishedPlan(MockMvc mockMvc, int planCount, String majorCode)
            throws Exception {
        String planId = readField(postOk(mockMvc, "/api/edu/admissions/plans",
                planBody(planCount, majorCode)), "planId");
        mockMvc.perform(asAll(post("/api/edu/admissions/plans/" + planId + "/publish")
                .header("Idempotency-Key", idem()))).andReturn();
        return planId;
    }

    static String createApplication(MockMvc mockMvc, String planId, String name, String idCard,
                                    String majorCode) throws Exception {
        return readField(postOk(mockMvc, "/api/edu/admissions/applications",
                applicationBody(planId, name, idCard, majorCode)), "applicationId");
    }

    static void approveApplication(MockMvc mockMvc, String applicationId) throws Exception {
        postOk(mockMvc, "/api/edu/admissions/applications/" + applicationId + "/review",
                json(Map.of("result", "APPROVED", "reason", "材料齐全")));
    }

    static String issueOffer(MockMvc mockMvc, String applicationId) throws Exception {
        String body = postOk(mockMvc, "/api/edu/admissions/offers", json(Map.of(
                "applicationIds", List.of(applicationId),
                "acceptDeadline", Instant.now().plus(1, ChronoUnit.DAYS).toString(),
                "depositAmount", 1000))).getResponse().getContentAsString();
        JsonNode node = MAPPER.readTree(body).path("data").path("succeeded").path(0);
        return node.path("offerId").asText();
    }

    static void confirmOffer(MockMvc mockMvc, String offerId) throws Exception {
        postOk(mockMvc, "/api/edu/admissions/offers/" + offerId + "/confirm",
                json(Map.of("manualPaymentNo", "RCPT-" + idem().substring(0, 8),
                        "manualAmount", 1000)));
    }

    static Map<String, Object> enrollStudent(MockMvc mockMvc, String name, String idCard,
                                             String planId, String majorCode) throws Exception {
        String applicationId = createApplication(mockMvc, planId, name, idCard, majorCode);
        approveApplication(mockMvc, applicationId);
        String offerId = issueOffer(mockMvc, applicationId);
        confirmOffer(mockMvc, offerId);
        String enrollmentBody = json(Map.of("offerId", offerId, "campusId", CAMPUS,
                "departmentId", DEPT, "majorCode", majorCode));
        JsonNode enrollment = data(postOk(mockMvc, "/api/edu/admissions/enrollments",
                enrollmentBody));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("studentId", enrollment.path("studentId").asText());
        result.put("studentNo", enrollment.path("studentNo").asText());
        result.put("enrollmentId", enrollment.path("enrollmentId").asText());
        result.put("offerId", offerId);
        result.put("applicationId", applicationId);
        result.put("planId", planId);
        return result;
    }

    static String createCourse(MockMvc mockMvc, String code, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("courseCode", code);
        body.put("name", name);
        body.put("credits", 3.0);
        body.put("totalHours", 48);
        body.put("theoryHours", 32);
        body.put("practiceHours", 16);
        body.put("courseType", "REQUIRED");
        body.put("assessmentType", "EXAM");
        body.put("departmentId", DEPT);
        return readField(postOk(mockMvc, "/api/edu/academic/courses", json(body)), "courseId");
    }

    static String createApprovedTeachingPlan(MockMvc mockMvc, String courseId, String majorCode,
                                             String grade) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("term", currentTerm());
        body.put("courseId", courseId);
        body.put("departmentId", DEPT);
        body.put("majorCode", majorCode);
        body.put("grade", grade);
        body.put("credits", 3.0);
        body.put("totalHours", 48);
        body.put("weeklyHours", 4.0);
        body.put("startWeek", 1);
        body.put("endWeek", 16);
        body.put("weekPattern", "ALL");
        body.put("assessmentType", "EXAM");
        body.put("teacherId", "t_001");
        String planId = readField(postOk(mockMvc, "/api/edu/academic/teaching-plans", json(body)),
                "teachingPlanId");
        postOk(mockMvc, "/api/edu/academic/teaching-plans/" + planId + "/approve",
                json(Map.of("decision", "APPROVE")));
        return planId;
    }

    static String createTeachingClass(MockMvc mockMvc, String className, String courseId,
                                      String planId, String majorCode, int capacity)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("classType", "TEACHING");
        body.put("className", className);
        body.put("term", currentTerm());
        body.put("courseId", courseId);
        body.put("teachingPlanId", planId);
        body.put("teacherId", "t_001");
        body.put("campusId", CAMPUS);
        body.put("departmentId", DEPT);
        body.put("majorCode", majorCode);
        body.put("grade", "2026");
        body.put("capacity", capacity);
        return readField(postOk(mockMvc, "/api/edu/academic/classes", json(body)), "classId");
    }

    static String scheduleBody(String classId, String teacherId, String roomId, int weekday,
                               int periodStart, int periodEnd, String weekPattern) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("term", currentTerm());
        body.put("classId", classId);
        body.put("teacherId", teacherId);
        body.put("roomId", roomId);
        body.put("roomText", "教学楼" + roomId);
        body.put("roomCapacity", 100);
        body.put("weekday", weekday);
        body.put("periodStart", periodStart);
        body.put("periodEnd", periodEnd);
        body.put("weekStart", 1);
        body.put("weekEnd", 16);
        body.put("weekPattern", weekPattern);
        return json(body);
    }

    // ---------------------------------------------------------------- 断言辅助

    static String readField(MvcResult result, String field) throws Exception {
        return MAPPER.readTree(body(result)).path("data").path(field).asText();
    }

    static JsonNode data(MvcResult result) throws Exception {
        return MAPPER.readTree(body(result)).path("data");
    }

    static String errorCode(MvcResult result) throws Exception {
        return MAPPER.readTree(body(result)).path("code").asText();
    }

    static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static List<String> idCards(int count, String prefix) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String suffix = String.format("%03d", i);
            ids.add(prefix + suffix + "X");
        }
        return ids;
    }
}
