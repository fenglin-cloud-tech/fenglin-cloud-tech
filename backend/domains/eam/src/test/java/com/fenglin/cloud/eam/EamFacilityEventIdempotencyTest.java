package com.fenglin.cloud.eam;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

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

import com.fenglin.cloud.eam.event.EamTopics;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设施与空间事件与操作幂等：重复放行、重复抄表、重复分摊均被拒绝，
 * 对应 Outbox 事件与业务明细只落一条；取消预约后时段可重新预约并再次发布事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_facility_event;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamFacilityEventIdempotencyTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void visitorCheckInPublishesSingleEvent() throws Exception {
        LocalDateTime start = LocalDateTime.now().plusDays(2).withSecond(0).withNano(0);
        JsonNode visitor = read(post("/api/eam/facility/visitors"), """
                {"visitorName":"幂等访客","visitorCompany":"幂等测试公司","hostName":"测试用户",
                 "scheduledStart":"%s","scheduledEnd":"%s"}
                """.formatted(start, start.plusHours(1)));
        String visitorId = visitor.path("id").asText();
        read(post("/api/eam/facility/visitors/" + visitorId + "/register"), null);
        JsonNode checkedIn = read(post("/api/eam/facility/visitors/" + visitorId + "/check-in"),
                "{}");
        assertEquals("CHECKED_IN", checkedIn.path("status").asText());
        assertEquals(1, countEvents(EamTopics.VISITOR_CHECKED_IN));

        mockMvc.perform(as(post("/api/eam/facility/visitors/" + visitorId + "/check-in"),
                        "tnt_demo", "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, countEvents(EamTopics.VISITOR_CHECKED_IN), "重复放行不得再次发布事件");

        Map<String, Object> event = jdbc.queryForMap(
                "SELECT payload, tenant_id FROM outbox_event WHERE topic = ?",
                EamTopics.VISITOR_CHECKED_IN);
        assertEquals("tnt_demo", event.get("tenant_id"));
        JsonNode payload = MAPPER.readTree(String.valueOf(event.get("payload"))).path("payload");
        assertEquals(visitorId, payload.path("visitorId").asText());
        assertEquals(checkedIn.path("visitNo").asText(), payload.path("visitNo").asText());
        assertTrue(payload.path("checkedInAt").asText().length() > 0);
    }

    @Test
    void energyReadingAndAllocationAreIdempotent() throws Exception {
        mockMvc.perform(as(post("/api/eam/facility/energy-readings"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"meterId\":\"mtr_demo_hq_elec\",\"period\":\"2026-12\","
                                + "\"currentReading\":145300}"))
                .andExpect(status().isConflict());

        JsonNode allocation = read(post("/api/eam/facility/energy-allocations"),
                "{\"period\":\"2026-12\",\"basis\":\"HEADCOUNT\"}");
        assertEquals("HEADCOUNT", allocation.path("basis").asText());
        int rows = allocation.path("items").size();
        assertTrue(rows >= 4);

        mockMvc.perform(as(post("/api/eam/facility/energy-allocations"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-12\",\"basis\":\"AREA\"}"))
                .andExpect(status().isConflict());
        assertEquals(rows, jdbc.queryForObject("SELECT COUNT(*) FROM eam_energy_allocation"
                + " WHERE tenant_id = ? AND period_no = ?", Integer.class, "tnt_demo", "2026-12"));
    }

    @Test
    void cancelledBookingReleasesSlotAndPublishesAgain() throws Exception {
        LocalDate date = LocalDate.now().plusDays(2);
        String body = """
                {"meetingRoomId":"mr_demo_801","title":"幂等会议","bookingDate":"%s",
                 "startTime":"16:00","endTime":"17:00","attendeeCount":4}
                """.formatted(date);
        JsonNode booking = read(post("/api/eam/facility/bookings"), body);
        String bookingId = booking.path("id").asText();
        assertEquals(1, countEvents(EamTopics.FACILITY_BOOKED));

        read(post("/api/eam/facility/bookings/" + bookingId + "/cancel"),
                "{\"reason\":\"时间调整\"}");
        JsonNode rebooked = read(post("/api/eam/facility/bookings"), body);
        assertEquals("BOOKED", rebooked.path("status").asText());
        assertTrue(!bookingId.equals(rebooked.path("id").asText()));
        assertEquals(2, countEvents(EamTopics.FACILITY_BOOKED));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM eam_room_booking"
                + " WHERE tenant_id = ? AND meeting_room_id = ? AND booking_date = ?"
                + " AND status = 'BOOKED'", Integer.class, "tnt_demo", "mr_demo_801", date));
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private JsonNode read(MockHttpServletRequestBuilder
                                  builder, String body) throws Exception {
        var request = as(builder, "tnt_demo", "u_eam", "TENANT_ADMIN",
                EamTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
