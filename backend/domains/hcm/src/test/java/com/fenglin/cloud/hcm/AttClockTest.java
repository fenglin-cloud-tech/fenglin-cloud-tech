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

import static com.fenglin.cloud.hcm.AttTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 打卡判定与重复打卡幂等：迟到/早退按班次弹性与宽限计算，重复请求返回首次记录且只发布一条事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_clock;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttClockTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void lateAndEarlyLeaveAreJudgedByIdempotentClock() throws Exception {
        String body = """
                {"clockType":"IN","clockTime":"2026-12-18T09:30:00","source":"MOBILE",
                 "ip":"10.20.1.11","wifiSsid":"FL-OFFICE","latitude":31.230416,"longitude":121.473701,
                 "device":"iPhone 15","idempotencyKey":"it-clock-001"}
                """;
        String first = mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicate").value(false))
                .andExpect(jsonPath("$.data.record.status").value("LATE"))
                .andExpect(jsonPath("$.data.record.lateMinutes").value(20))
                .andExpect(jsonPath("$.data.record.source").value("MOBILE"))
                .andExpect(jsonPath("$.data.record.workDate").value("2026-12-18"))
                .andReturn().getResponse().getContentAsString();
        String firstId = MAPPER.readTree(first).path("data").path("record").path("id").asText();

        String second = mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicate").value(true))
                .andExpect(jsonPath("$.data.record.id").value(firstId))
                .andReturn().getResponse().getContentAsString();
        assertEquals(firstId, MAPPER.readTree(second).path("data").path("record").path("id").asText());
        assertEquals(1, clockCount("2026-12-18", "IN"));
        assertEquals(1, outboxClockEvents());

        mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clockType":"OUT","clockTime":"2026-12-18T17:30:00","source":"WEB",
                                 "idempotencyKey":"it-clock-002"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record.status").value("EARLY_LEAVE"))
                .andExpect(jsonPath("$.data.record.earlyMinutes").value(25));

        mockMvc.perform(as(get("/api/hcm/attendance/records?from=2026-12-16&to=2026-12-18"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5));

        String calendar = mockMvc.perform(as(get("/api/hcm/attendance/calendar?month=2026-12"),
                        "tnt_demo", "u_zhangsan", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.month").value("2026-12"))
                .andReturn().getResponse().getContentAsString();
        boolean lateDay = false;
        for (JsonNode day : MAPPER.readTree(calendar).path("data").path("items")) {
            if ("2026-12-18".equals(day.path("date").asText())) {
                lateDay = "LATE".equals(day.path("status").asText());
            }
        }
        assertEquals(true, lateDay);

        mockMvc.perform(as(get("/api/hcm/attendance/today"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.id").value("emp_demo_001"))
                .andExpect(jsonPath("$.data.date").isNotEmpty());

        String missing = mockMvc.perform(as(get("/api/hcm/attendance/exceptions"
                                + "?from=2026-12-14&to=2026-12-14"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        boolean missingClock = false;
        for (JsonNode item : MAPPER.readTree(missing).path("data")) {
            if ("MISSING_CLOCK".equals(item.path("type").asText())
                    && "2026-12-14".equals(item.path("workDate").asText())) {
                missingClock = true;
            }
        }
        assertEquals(true, missingClock);
    }

    private int clockCount(String workDate, String clockType) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM att_clock_record
                WHERE tenant_id = 'tnt_demo' AND employee_id = 'emp_demo_001'
                  AND work_date = ? AND clock_type = ?
                """, Integer.class, java.sql.Date.valueOf(workDate), clockType);
        return count == null ? 0 : count;
    }

    private int outboxClockEvents() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ?", Integer.class,
                AttTopics.CLOCKED);
        return count == null ? 0 : count;
    }
}
