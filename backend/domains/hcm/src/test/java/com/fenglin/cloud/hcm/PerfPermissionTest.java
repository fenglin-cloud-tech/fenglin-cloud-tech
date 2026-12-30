package com.fenglin.cloud.hcm;

import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static com.fenglin.cloud.hcm.HcmTestSupport.asUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 绩效权限与数据范围：hcm:perf:read/write/close 权限点，
 * 员工仅本人、HR 经理本子树、HR 管理员全租户，自评/上级评身份校验。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:perf_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class PerfPermissionTest {

    private static final String[] HR_PERMS = {"hcm:perf:read", "hcm:perf:write"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readRequiresPerfReadPermission() throws Exception {
        mockMvc.perform(as(get("/api/hcm/performance/cycles"), "tnt_demo", "EMPLOYEE",
                        "workbench:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/hcm/performance/cycles"), "tnt_demo", "EMPLOYEE",
                        "hcm:perf:read"))
                .andExpect(status().isOk());
    }

    @Test
    void employeeSeesOnlyOwnGoalsAndReviews() throws Exception {
        JsonNode goals = read(get("/api/hcm/performance/cycles/perf_cycle_demo_2026/goals"),
                "u_zhangsan", "EMPLOYEE", "hcm:perf:read");
        assertEquals(1, goals.path("data").size());
        assertEquals("emp_demo_001", goals.path("data").get(0).path("employeeId").asText());

        JsonNode reviews = read(get("/api/hcm/performance/cycles/perf_cycle_demo_2026/reviews"),
                "u_zhangsan", "EMPLOYEE", "hcm:perf:read");
        assertEquals(2, reviews.path("data").size());
        for (JsonNode review : reviews.path("data")) {
            assertEquals("emp_demo_001", review.path("employeeId").asText());
        }

        mockMvc.perform(asUser(get("/api/hcm/performance/cycles/perf_cycle_demo_2026/goals"
                                + "?employeeId=emp_demo_003"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "hcm:perf:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void employeeCannotManageCycles() throws Exception {
        mockMvc.perform(asUser(post("/api/hcm/performance/cycles"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "hcm:perf:read", "hcm:perf:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"PERF-EMP-2026","name":"员工自建周期","periodType":"ANNUAL",
                                 "periodStart":"2026-01-01","periodEnd":"2026-12-31"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void selfAndManagerReviewIdentityIsEnforced() throws Exception {
        JsonNode cycle = MAPPER.readTree(mockMvc.perform(as(
                        post("/api/hcm/performance/cycles"), "tnt_demo", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"PERF-T-2026","name":"权限验证周期","periodType":"ANNUAL",
                                 "periodStart":"2026-01-01","periodEnd":"2026-12-31"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        String cycleId = cycle.path("data").path("id").asText();
        mockMvc.perform(as(post("/api/hcm/performance/cycles/" + cycleId + "/status"), "tnt_demo",
                        "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        String selfReview = """
                {"employeeId":"emp_demo_001","reviewType":"SELF","score":88,
                 "comment":"本人年度总结","submit":true}
                """;
        mockMvc.perform(asUser(post("/api/hcm/performance/cycles/" + cycleId + "/reviews"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(selfReview))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewType").value("SELF"))
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.grade").value("B"));

        mockMvc.perform(asUser(post("/api/hcm/performance/cycles/" + cycleId + "/reviews"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(selfReview))
                .andExpect(status().isConflict());

        mockMvc.perform(asUser(post("/api/hcm/performance/cycles/" + cycleId + "/reviews"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_003","reviewType":"MANAGER","score":80}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(asUser(post("/api/hcm/performance/cycles/" + cycleId + "/reviews"),
                        "tnt_demo", "u_hradmin", "HR_ADMIN", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_001","reviewType":"MANAGER","score":85}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("上级评必须由该员工的直属上级提交"));

        mockMvc.perform(asUser(post("/api/hcm/performance/cycles/" + cycleId + "/reviews"),
                        "tnt_demo", "u_hrmanager", "HR_MANAGER", HR_PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_006","reviewType":"MANAGER","score":91,
                                 "comment":"年度表现优秀","submit":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewerEmployeeId").value("emp_demo_003"))
                .andExpect(jsonPath("$.data.grade").value("A"));
    }

    @Test
    void hrManagerSeesSubtreeGoalsOnly() throws Exception {
        JsonNode goals = read(get("/api/hcm/performance/cycles/perf_cycle_demo_2026/goals"),
                "u_hrmanager", "HR_MANAGER", "hcm:perf:read");
        Set<String> expected = Set.of("emp_demo_002", "emp_demo_003", "emp_demo_006",
                "emp_demo_010");
        assertEquals(expected.size(), goals.path("data").size());
        for (JsonNode goal : goals.path("data")) {
            assertTrue(expected.contains(goal.path("employeeId").asText()),
                    "HR 经理只能看到本子树目标：" + goal.path("employeeId").asText());
        }
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String userId, String role, String... permissions)
            throws Exception {
        String body = mockMvc.perform(asUser(builder, "tnt_demo", userId, role, permissions))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
