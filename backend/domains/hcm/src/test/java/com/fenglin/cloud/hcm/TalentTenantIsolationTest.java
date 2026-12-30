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
 * 跨租户隔离：招聘与绩效数据只能在本租户内读取，跨租户查询返回空集或 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:talent_tenant;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class TalentTenantIsolationTest {

    private static final String[] PERMS = {"hcm:recruit:read", "hcm:perf:read"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void secondTenantCannotReadDemoRecruitmentData() throws Exception {
        JsonNode requisitions = read(get("/api/hcm/recruit/requisitions"), "tnt_second");
        assertEquals(0, requisitions.path("data").path("total").asInt());

        JsonNode candidates = read(get("/api/hcm/recruit/candidates"), "tnt_second");
        assertEquals(0, candidates.path("data").path("total").asInt());

        JsonNode offers = read(get("/api/hcm/recruit/offers"), "tnt_second");
        assertEquals(0, offers.path("data").path("total").asInt());

        mockMvc.perform(as(get("/api/hcm/recruit/requisitions/rq_demo_001"), "tnt_second",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/hcm/recruit/candidates/cand_demo_001"), "tnt_second",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/hcm/recruit/offers/offer_demo_001"), "tnt_second",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void secondTenantCannotReadDemoPerformanceData() throws Exception {
        JsonNode cycles = read(get("/api/hcm/performance/cycles"), "tnt_second");
        assertEquals(0, cycles.path("data").path("total").asInt());

        mockMvc.perform(as(get("/api/hcm/performance/cycles/perf_cycle_demo_2026"), "tnt_second",
                        "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/hcm/performance/cycles/perf_cycle_demo_2026/goals"),
                        "tnt_second", "TENANT_ADMIN", PERMS))
                .andExpect(status().isNotFound());
    }

    @Test
    void demoSeesOwnTalentData() throws Exception {
        JsonNode requisitions = read(get("/api/hcm/recruit/requisitions"), "tnt_demo");
        assertEquals(5, requisitions.path("data").path("total").asInt());
        JsonNode cycles = read(get("/api/hcm/performance/cycles"), "tnt_demo");
        assertEquals(1, cycles.path("data").path("total").asInt());
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String tenantId) throws Exception {
        String body = mockMvc.perform(as(builder, tenantId, "TENANT_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
