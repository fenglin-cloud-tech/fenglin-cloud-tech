package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 考勤冒烟链路：打卡 → 派生异常 → 员工申诉 → 经理处理 → 月度汇总与月结。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttSmokeFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void clockAppealResolveAndMonthlyReport() throws Exception {
        mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clockType":"IN","clockTime":"2026-12-18T09:40:00","source":"MOBILE",
                                 "idempotencyKey":"smoke-clock-001","remark":"地铁故障"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record.status").value("LATE"))
                .andExpect(jsonPath("$.data.record.lateMinutes").value(30));

        JsonNode exceptions = read(get("/api/hcm/attendance/exceptions?from=2026-12-18&to=2026-12-18"),
                "tnt_demo", "u_zhangsan", "EMPLOYEE", "att:read");
        JsonNode late = null;
        for (JsonNode item : exceptions.path("data")) {
            if ("2026-12-18".equals(item.path("workDate").asText())
                    && "LATE".equals(item.path("type").asText())) {
                late = item;
            }
        }
        assertTrue(late != null, "打卡后应派生迟到异常");
        String exceptionId = late.path("id").asText();
        assertEquals("OPEN", late.path("status").asText());

        mockMvc.perform(as(post("/api/hcm/attendance/exceptions/" + exceptionId + "/appeal"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"地铁故障延误，附运营公告\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPEALED"));

        mockMvc.perform(as(post("/api/hcm/attendance/exceptions/" + exceptionId + "/resolve"),
                        "tnt_demo", "u_hradmin", "HR_ADMIN", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolution\":\"核实地铁故障，免除本次迟到\",\"accepted\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"));

        mockMvc.perform(as(post("/api/hcm/attendance/summary/2026-12/close"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:summary:close")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"冒烟月结\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.employeeCount").value(10));

        JsonNode summary = read(get("/api/hcm/attendance/summary?month=2026-12&employeeId=emp_demo_001"),
                "tnt_demo", "u_hradmin", "HR_ADMIN", "att:read");
        assertEquals("CLOSED", summary.path("data").path("status").asText());
        JsonNode row = summary.path("data").path("employees").get(0);
        assertEquals("emp_demo_001", row.path("employeeId").asText());
        assertEquals(1, row.path("lateCount").asInt(), "已免除的申诉不应计入迟到次数");
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String tenantId, String userId, String role,
                          String... permissions) throws Exception {
        String body = mockMvc.perform(as(builder, tenantId, userId, role, permissions))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }
}
