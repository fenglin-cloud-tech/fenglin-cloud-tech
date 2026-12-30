package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离：培训课程、计划、班次、报名、证书与合规数据只能在本租户内读取。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:training_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class TrainingTenantIsolationTest {

    private static final String[] PERMS = {"hcm:training:read"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void secondTenantCannotReadDemoTrainingData() throws Exception {
        assertEquals(0, read(get("/api/hcm/training/courses"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(0, read(get("/api/hcm/training/plans"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(0, read(get("/api/hcm/training/sessions"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(0, read(get("/api/hcm/training/enrollments"), "tnt_second")
                .path("data").path("total").asInt());
        assertEquals(0, read(get("/api/hcm/training/certificates"), "tnt_second")
                .path("data").path("total").asInt());

        mockMvc.perform(as(get("/api/hcm/training/courses/crs_demo_001"), "tnt_second",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/hcm/training/plans/plan_demo_2026"), "tnt_second",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(get("/api/hcm/training/sessions/ses_demo_001"), "tnt_second",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        JsonNode compliance = read(get("/api/hcm/training/compliance"), "tnt_second");
        assertEquals(0, compliance.path("data").path("items").size());
    }

    @Test
    void demoTenantSeesSeedTrainingData() throws Exception {
        JsonNode courses = read(get("/api/hcm/training/courses"), "tnt_demo");
        assertEquals(4, courses.path("data").path("total").asInt());
        JsonNode sessions = read(get("/api/hcm/training/sessions"), "tnt_demo");
        assertEquals(4, sessions.path("data").path("total").asInt());
        JsonNode certificates = read(get("/api/hcm/training/certificates"), "tnt_demo");
        assertEquals(5, certificates.path("data").path("total").asInt());
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String tenantId) throws Exception {
        String body = mockMvc.perform(as(builder, tenantId, "TENANT_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
