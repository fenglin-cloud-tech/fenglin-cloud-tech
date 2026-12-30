package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.oac.event.OacTopics;

import static com.fenglin.cloud.oac.OacTestSupport.createMeeting;
import static com.fenglin.cloud.oac.OacTestSupport.createTask;
import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 事件幂等：公告发布、会议创建与任务指派只在业务状态真正跃迁时写入 Outbox，
 * 重复请求被状态机或字段比对拦截，不重复产生事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacEventIdempotencyTest {

    private static String taskId;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void announcementPublishedOnce() throws Exception {
        read(mockMvc, post("/api/oac/announcements/ann_demo_004/publish"), null);
        assertEquals(1, countEvents(OacTopics.ANNOUNCEMENT_PUBLISHED));

        expectError(mockMvc, post("/api/oac/announcements/ann_demo_004/publish"), null, 409);
        assertEquals(1, countEvents(OacTopics.ANNOUNCEMENT_PUBLISHED));

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, OacTopics.ANNOUNCEMENT_PUBLISHED);
        assertTrue(payload.contains("ann_demo_004"), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);

        // 重复已读不产生重复回执
        read(mockMvc, post("/api/oac/announcements/ann_demo_003/read"), null);
        read(mockMvc, post("/api/oac/announcements/ann_demo_003/read"), null);
        Integer receipts = jdbc.queryForObject("SELECT COUNT(*) FROM oac_announcement_read"
                + " WHERE tenant_id = ? AND announcement_id = ?", Integer.class, "tnt_demo",
                "ann_demo_003");
        assertEquals(1, receipts);
    }

    @Test
    @Order(2)
    void meetingCreatedOncePerBooking() throws Exception {
        createMeeting(mockMvc, "room_demo_003", "2026-12-26T09:00:00", "2026-12-26T10:00:00",
                "幂等会议");
        assertEquals(1, countEvents(OacTopics.MEETING_CREATED));

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, OacTopics.MEETING_CREATED);
        assertTrue(payload.contains("幂等会议"), payload);
        assertTrue(payload.contains("participantIds"), payload);
    }

    @Test
    @Order(3)
    void taskAssignedOnlyOnCreationAndReassignment() throws Exception {
        JsonNode created = createTask(mockMvc, "幂等任务", "u_zhangsan", "2026-12-27");
        taskId = created.path("id").asText();
        assertEquals(1, countEvents(OacTopics.TASK_ASSIGNED));

        read(mockMvc, put("/api/oac/tasks/" + taskId), "{\"description\":\"补充说明\"}");
        assertEquals(1, countEvents(OacTopics.TASK_ASSIGNED), "非指派字段修改不发事件");

        read(mockMvc, put("/api/oac/tasks/" + taskId),
                "{\"assigneeId\":\"u_tadmin\",\"assigneeName\":\"租户管理员\"}");
        assertEquals(2, countEvents(OacTopics.TASK_ASSIGNED), "改派只新增一次事件");

        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?"
                + " ORDER BY created_at DESC LIMIT 1", String.class, OacTopics.TASK_ASSIGNED);
        assertTrue(payload.contains("u_tadmin"), payload);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
