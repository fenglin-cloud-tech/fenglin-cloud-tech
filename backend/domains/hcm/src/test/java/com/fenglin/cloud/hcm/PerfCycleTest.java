package com.fenglin.cloud.hcm;

import java.math.BigDecimal;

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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 绩效周期：DRAFT→ACTIVE→CALIBRATION→CLOSED 状态机、校准、结果生成与关闭后不可变。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:perf_cycle;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class PerfCycleTest {

    private static final String[] PERMS = {"hcm:perf:read", "hcm:perf:write", "hcm:perf:close"};
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void cycleClosesWithCalibratedResults() throws Exception {
        JsonNode cycles = read(get("/api/hcm/performance/cycles"));
        assertEquals(1, cycles.path("data").path("total").asInt());
        assertEquals("ACTIVE", cycles.path("data").path("items").get(0).path("status").asText());

        JsonNode detail = read(get("/api/hcm/performance/cycles/perf_cycle_demo_2026"));
        assertEquals(10, detail.path("data").path("cycle").path("goalCount").asInt());
        assertEquals(14, detail.path("data").path("cycle").path("reviewCount").asInt());

        mockMvc.perform(as(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/status"),
                        "tnt_demo", "HR_ADMIN", "hcm:perf:read", "hcm:perf:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CALIBRATION\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CALIBRATION"));

        mockMvc.perform(as(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/calibrations"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_001","calibratedScore":95,
                                 "comment":"年度技术贡献突出"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.calibratedScore").value(95.0))
                .andExpect(jsonPath("$.data.grade").value("A"))
                .andExpect(jsonPath("$.data.employeeName").value("张三"));

        mockMvc.perform(as(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.closedBy").value("测试用户"));

        JsonNode results = read(get("/api/hcm/performance/cycles/perf_cycle_demo_2026/results"));
        assertEquals(6, results.path("data").size());
        JsonNode first = null;
        for (JsonNode item : results.path("data")) {
            if ("emp_demo_001".equals(item.path("employeeId").asText())) {
                first = item;
            }
        }
        assertTrue(first != null, "关闭后应生成张三的绩效结果");
        assertEquals(0, new BigDecimal("95").compareTo(first.path("finalScore").decimalValue()));
        assertEquals("A", first.path("grade").asText());
        assertEquals("TOP", first.path("bucket").asText());

        mockMvc.perform(as(post("/api/hcm/performance/cycles/perf_cycle_demo_2026/status"),
                        "tnt_demo", "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(as(put("/api/hcm/performance/goals/perf_goal_001"), "tnt_demo",
                        "HR_ADMIN", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":\"emp_demo_001\",\"objective\":\"关闭后修改\"}"))
                .andExpect(status().isConflict());
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder) throws Exception {
        String body = mockMvc.perform(as(builder, "tnt_demo", "HR_ADMIN", PERMS))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
