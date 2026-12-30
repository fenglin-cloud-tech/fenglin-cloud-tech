package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import com.fenglin.cloud.hcm.event.AttTopics;

import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 考勤事件幂等：重复打卡、重复审批与重复月结不得重复写入 Outbox 事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_event_idempotency;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttEventIdempotencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedActionsPublishSingleEvent() throws Exception {
        String clockBody = """
                {"clockType":"IN","clockTime":"2026-12-18T09:05:00","source":"WEB",
                 "idempotencyKey":"it-idem-clock"}
                """;
        mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON).content(clockBody))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read", "att:clock")
                        .contentType(MediaType.APPLICATION_JSON).content(clockBody))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers
                        .jsonPath("$.data.duplicate").value(true));
        assertEquals(1, eventCount(AttTopics.CLOCKED, "it-idem-clock"));

        mockMvc.perform(as(post("/api/hcm/attendance/leaves/lv_demo_002/approve"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/attendance/leaves/lv_demo_002/approve"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount(AttTopics.LEAVE_APPROVED, "lv_demo_002"));

        mockMvc.perform(as(post("/api/hcm/attendance/overtimes/ot_demo_002/approve"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/attendance/overtimes/ot_demo_002/approve"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount(AttTopics.OVERTIME_APPROVED, "ot_demo_002"));

        mockMvc.perform(as(post("/api/hcm/attendance/summary/2026-12/close"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:summary:close")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/hcm/attendance/summary/2026-12/close"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:summary:close")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, eventCount(AttTopics.MONTHLY_CLOSED, "2026-12"));
    }

    private int eventCount(String topic, String marker) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%" + marker + "%");
        return count == null ? 0 : count;
    }
}
