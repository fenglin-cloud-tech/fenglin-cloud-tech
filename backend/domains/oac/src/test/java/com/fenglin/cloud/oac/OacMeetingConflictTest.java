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
import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 会议：会议室冲突检测（边界相接不算冲突、取消后释放时段）、纪要与创建事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_meeting;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacMeetingConflictTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void roomsAndSeededMeetings() throws Exception {
        JsonNode rooms = read(mockMvc, get("/api/oac/meeting-rooms"), null);
        assertEquals(3, rooms.size());

        JsonNode meetings = read(mockMvc, get("/api/oac/meetings"), null);
        assertEquals(5, meetings.path("total").asInt());
        assertEquals("meet_demo_002", meetings.path("items").get(0).path("id").asText());
        assertTrue(meetings.path("items").get(0).path("participants").size() >= 2);

        JsonNode reminders = read(mockMvc, get("/api/oac/meetings/reminders?withinMinutes=10080"),
                null);
        assertTrue(reminders.isArray());
    }

    @Test
    @Order(2)
    void overlappingBookingIsRejectedButAdjacentSlotAccepted() throws Exception {
        expectError(mockMvc, post("/api/oac/meetings"), """
                {"title":"冲突会议","roomId":"room_demo_001","startTime":"2026-12-22T10:00:00",
                 "endTime":"2026-12-22T10:30:00"}
                """, 409);

        JsonNode adjacent = createMeeting(mockMvc, "room_demo_001", "2026-12-22T11:00:00",
                "2026-12-22T12:00:00", "边界会议");
        assertEquals("BOOKED", adjacent.path("status").asText());
        assertEquals("董事会会议室", adjacent.path("roomName").asText());
        assertEquals(2, adjacent.path("participants").size());
        assertEquals("ORGANIZER", adjacent.path("participants").get(0).path("role").asText());

        JsonNode otherRoom = createMeeting(mockMvc, "room_demo_002", "2026-12-22T09:00:00",
                "2026-12-22T11:00:00", "并行会议");
        assertEquals("room_demo_002", otherRoom.path("roomId").asText());

        assertEquals(2, countEvents(), "每次成功预约发布一次会议创建事件");
        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event"
                + " WHERE topic = ? LIMIT 1", String.class, OacTopics.MEETING_CREATED);
        assertTrue(payload.contains("\"tenantId\":\"tnt_demo\""), payload);
        assertTrue(payload.contains("participantIds"), payload);
    }

    @Test
    @Order(3)
    void invalidTimeRangeAndUpdateConflict() throws Exception {
        expectError(mockMvc, post("/api/oac/meetings"), """
                {"title":"时间倒挂","roomId":"room_demo_003","startTime":"2026-12-22T15:00:00",
                 "endTime":"2026-12-22T14:00:00"}
                """, 400);

        expectError(mockMvc, put("/api/oac/meetings/meet_demo_002"), """
                {"roomId":"room_demo_001","startTime":"2026-12-22T09:30:00",
                 "endTime":"2026-12-22T10:00:00"}
                """, 409);

        JsonNode moved = read(mockMvc, put("/api/oac/meetings/meet_demo_002"), """
                {"roomId":"room_demo_001","startTime":"2026-12-24T09:00:00",
                 "endTime":"2026-12-24T10:00:00"}
                """);
        assertTrue(moved.path("startTime").asText().startsWith("2026-12-24"));
        assertEquals(2, countEvents(), "改期不重复发布创建事件");
    }

    @Test
    @Order(4)
    void cancelledMeetingReleasesRoomSlot() throws Exception {
        JsonNode booked = createMeeting(mockMvc, "room_demo_001", "2026-12-25T09:00:00",
                "2026-12-25T10:00:00", "待取消会议");
        String meetingId = booked.path("id").asText();
        expectError(mockMvc, post("/api/oac/meetings"), """
                {"title":"重复预约","roomId":"room_demo_001","startTime":"2026-12-25T09:30:00",
                 "endTime":"2026-12-25T10:30:00"}
                """, 409);

        JsonNode cancelled = read(mockMvc,
                post("/api/oac/meetings/" + meetingId + "/cancel"), null);
        assertEquals("CANCELLED", cancelled.path("status").asText());
        expectError(mockMvc, post("/api/oac/meetings/" + meetingId + "/cancel"), null, 409);

        JsonNode rebooked = createMeeting(mockMvc, "room_demo_001", "2026-12-25T09:30:00",
                "2026-12-25T10:30:00", "取消后重订");
        assertEquals("BOOKED", rebooked.path("status").asText());
    }

    @Test
    @Order(5)
    void minutesAreCreatedAndUpdated() throws Exception {
        expectError(mockMvc, get("/api/oac/meetings/meet_demo_002/minutes"), null, 404);

        JsonNode created = read(mockMvc, put("/api/oac/meetings/meet_demo_002/minutes"),
                "{\"content\":\"评审结论：公告与文档权限通过。\"}");
        assertEquals("评审结论：公告与文档权限通过。", created.path("content").asText());

        JsonNode updated = read(mockMvc, put("/api/oac/meetings/meet_demo_002/minutes"),
                "{\"content\":\"评审结论：补充会议冲突用例。\"}");
        assertEquals(created.path("id").asText(), updated.path("id").asText());

        JsonNode fetched = read(mockMvc, get("/api/oac/meetings/meet_demo_002/minutes"), null);
        assertEquals("评审结论：补充会议冲突用例。", fetched.path("content").asText());

        JsonNode detail = read(mockMvc, get("/api/oac/meetings/meet_demo_002"), null);
        assertTrue(detail.path("hasMinutes").asBoolean());
    }

    private int countEvents() {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, OacTopics.MEETING_CREATED);
        return value == null ? 0 : value;
    }
}
