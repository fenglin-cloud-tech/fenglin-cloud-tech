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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.hcm.event.AttTopics;

import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 月度汇总与月结：统计口径、月结锁定、重复月结拦截与 monthly_closed 事件发布。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_summary;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttSummaryCloseTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void monthlySummaryAndCloseLocksTheMonth() throws Exception {
        JsonNode open = read(get("/api/hcm/attendance/summary?month=2026-12"), "tnt_demo",
                "u_hradmin", "HR_ADMIN", "att:read");
        assertEquals("OPEN", open.path("data").path("status").asText());
        assertEquals(10, open.path("data").path("employees").size());
        JsonNode zhang = findEmployee(open, "emp_demo_001");
        assertEquals(23, zhang.path("workDays").asInt());
        assertEquals(3, zhang.path("presentDays").asInt());
        assertEquals(2.0, zhang.path("leaveDays").asDouble(), 0.001);
        assertEquals(4.0, zhang.path("overtimeHours").asDouble(), 0.001);
        assertEquals(1, zhang.path("lateCount").asInt());
        // 缺勤按「截至当天的应出勤 − 已出勤 − 请假」计算，随自然日推进而变化，
        // 故与月结前的同一口径快照比对，验证月结前后统计一致而非固定常量。
        double openAbsentDays = open.path("data").path("totals").path("absentDays").asDouble();

        mockMvc.perform(as(post("/api/hcm/attendance/summary/2026-12/close"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:summary:close")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"12 月月结\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.employeeCount").value(10))
                .andExpect(jsonPath("$.data.totals.workDays").value(230))
                .andExpect(jsonPath("$.data.totals.presentDays").value(6))
                .andExpect(jsonPath("$.data.totals.leaveDays").value(3.0))
                .andExpect(jsonPath("$.data.totals.overtimeHours").value(4.0))
                .andExpect(jsonPath("$.data.totals.lateCount").value(2))
                .andExpect(jsonPath("$.data.totals.earlyCount").value(1))
                .andExpect(jsonPath("$.data.totals.absentDays").value(openAbsentDays));

        assertEquals(1, monthClosedEvents("2026-12"));

        mockMvc.perform(as(post("/api/hcm/attendance/summary/2026-12/close"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:summary:close")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));

        mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clockType\":\"IN\",\"clockTime\":\"2026-12-18T09:00:00\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL100409"));

        mockMvc.perform(as(post("/api/hcm/attendance/leaves"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"leaveTypeId":"lt_demo_annual","startDate":"2026-12-21",
                                 "endDate":"2026-12-21","reason":"补休"}
                                """))
                .andExpect(status().isConflict());

        JsonNode closed = read(get("/api/hcm/attendance/summary?month=2026-12"), "tnt_demo",
                "u_hradmin", "HR_ADMIN", "att:read");
        assertEquals("CLOSED", closed.path("data").path("status").asText());
        assertEquals(230, closed.path("data").path("totals").path("workDays").asInt());
        assertEquals(10, closed.path("data").path("employees").size());
        assertEquals(1, monthClosedEvents("2026-12"));

        // 未来月份不允许月结。
        mockMvc.perform(as(post("/api/hcm/attendance/summary/2027-01/close"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:summary:close")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String tenantId, String userId, String role,
                          String... permissions) throws Exception {
        String body = mockMvc.perform(as(builder, tenantId, userId, role, permissions))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return MAPPER.readTree(body);
    }

    private static JsonNode findEmployee(JsonNode summary, String employeeId) {
        for (JsonNode row : summary.path("data").path("employees")) {
            if (employeeId.equals(row.path("employeeId").asText())) {
                return row;
            }
        }
        throw new AssertionError("未找到员工汇总：" + employeeId);
    }

    private int monthClosedEvents(String month) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, AttTopics.MONTHLY_CLOSED, "%\"month\":\"" + month + "\"%");
        return count == null ? 0 : count;
    }
}
