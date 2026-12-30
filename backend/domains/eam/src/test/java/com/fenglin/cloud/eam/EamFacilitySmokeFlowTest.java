package com.fenglin.cloud.eam;

import java.math.BigDecimal;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设施与空间冒烟链路：工位分配 → 会议室预约冲突 → 访客登记放行 → 物业工单闭环。
 * 同时校验预约/访客事件写入 Outbox、访客放行落通行记录、能耗分摊可执行且不可重复。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_facility_smoke;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamFacilitySmokeFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void workstationBookingVisitorAndWorkOrderFlow() throws Exception {
        // 1. 工位分配与占用率
        JsonNode assigned = read(post("/api/eam/facility/workstations/ws_demo_503/assign"),
                """
                {"occupantId":"u_smoke","occupantName":"冒烟测试员",
                 "departmentId":"dept_demo_rd","departmentName":"研发中心"}
                """);
        assertEquals("OCCUPIED", assigned.path("status").asText());
        assertEquals("u_smoke", assigned.path("occupantId").asText());

        mockMvc.perform(as(post("/api/eam/facility/workstations/ws_demo_503/assign"), "tnt_demo",
                        "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"occupantId\":\"u_other\",\"occupantName\":\"李四\"}"))
                .andExpect(status().isConflict());

        JsonNode occupancy = read(get("/api/eam/facility/occupancy"), null);
        assertEquals(13, occupancy.path("totalSeats").asInt());
        assertEquals(8, occupancy.path("occupiedSeats").asInt(), "分配后占用 8 个工位");
        assertTrue(occupancy.path("byBuilding").size() >= 1);
        assertTrue(occupancy.path("byFloor").size() >= 1);

        // 2. 会议室预约成功与冲突校验
        LocalDate bookingDate = LocalDate.now().plusDays(3);
        JsonNode booking = read(post("/api/eam/facility/bookings"), """
                {"meetingRoomId":"mr_demo_601","title":"设施冒烟评审会","organizerId":"u_smoke",
                 "organizerName":"冒烟测试员","departmentName":"研发中心","bookingDate":"%s",
                 "startTime":"10:00","endTime":"11:00","attendeeCount":6}
                """.formatted(bookingDate));
        assertEquals("BOOKED", booking.path("status").asText());
        String bookingId = booking.path("id").asText();
        String bookingEventId = booking.path("eventId").asText();
        assertTrue(bookingEventId.startsWith("evt_"));

        mockMvc.perform(as(post("/api/eam/facility/bookings"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"meetingRoomId":"mr_demo_601","title":"冲突会议",
                                 "bookingDate":"%s","startTime":"10:30","endTime":"11:30"}
                                """.formatted(bookingDate)))
                .andExpect(status().isConflict());

        JsonNode bookingEvent = payload(bookingEventId, EamTopics.FACILITY_BOOKED);
        assertEquals(bookingId, bookingEvent.path("bookingId").asText());
        assertEquals("MR-601", bookingEvent.path("roomCode").asText());
        assertEquals("10:00", bookingEvent.path("startTime").asText());
        assertEquals(6, bookingEvent.path("attendeeCount").asInt());

        // 3. 访客预约 → 登记 → 放行
        LocalDateTime visitStart = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);
        JsonNode visitor = read(post("/api/eam/facility/visitors"), """
                {"visitorName":"冒烟访客","visitorPhone":"13800009999",
                 "visitorCompany":"冒烟科技有限公司","hostId":"u_smoke","hostName":"冒烟测试员",
                 "hostDepartment":"研发中心","purpose":"设施联调","buildingId":"bld_demo_hq",
                 "floorId":"flr_demo_hq5","scheduledStart":"%s","scheduledEnd":"%s"}
                """.formatted(visitStart, visitStart.plusHours(2)));
        assertEquals("PENDING", visitor.path("status").asText());
        String visitorId = visitor.path("id").asText();

        JsonNode registered = read(post("/api/eam/facility/visitors/" + visitorId + "/register"),
                null);
        assertEquals("REGISTERED", registered.path("status").asText());
        assertTrue(registered.path("badgeNo").asText().startsWith("B-"));

        JsonNode checkedIn = read(post("/api/eam/facility/visitors/" + visitorId + "/check-in"),
                "{\"deviceId\":\"dev_visitor_gate_01\"}");
        assertEquals("CHECKED_IN", checkedIn.path("status").asText());
        String visitorEventId = checkedIn.path("eventId").asText();
        assertTrue(visitorEventId.startsWith("evt_"));

        JsonNode visitorEvent = payload(visitorEventId, EamTopics.VISITOR_CHECKED_IN);
        assertEquals(visitorId, visitorEvent.path("visitorId").asText());
        assertEquals("冒烟访客", visitorEvent.path("visitorName").asText());
        assertTrue(visitorEvent.path("checkedInAt").asText().length() > 0);

        mockMvc.perform(as(post("/api/eam/facility/visitors/" + visitorId + "/check-in"),
                        "tnt_demo", "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());

        JsonNode accessRecords = read(
                get("/api/eam/facility/access-records?subjectId=" + visitorId), null);
        assertEquals(1, accessRecords.path("total").asInt());
        assertEquals("VISITOR", accessRecords.path("items").get(0).path("subjectType").asText());
        assertEquals("ALLOWED", accessRecords.path("items").get(0).path("result").asText());

        // 4. 门禁模拟：有效权限放行、离线设备拒绝
        read(post("/api/eam/facility/access-rules"), """
                {"subjectType":"EMPLOYEE","subjectId":"u_smoke","subjectName":"冒烟测试员",
                 "buildingId":"bld_demo_hq","validFrom":"2020-01-01"}
                """);
        JsonNode allowed = read(post("/api/eam/facility/access-records"), """
                {"subjectType":"EMPLOYEE","subjectId":"u_smoke","subjectName":"冒烟测试员",
                 "buildingId":"bld_demo_hq","floorId":"flr_demo_hq5","deviceId":"dev_hq5_west",
                 "direction":"IN"}
                """);
        assertEquals("ALLOWED", allowed.path("result").asText());

        JsonNode denied = read(post("/api/eam/facility/access-records"), """
                {"subjectType":"EMPLOYEE","subjectId":"u_smoke","subjectName":"冒烟测试员",
                 "buildingId":"bld_demo_hq","deviceId":"dev_offline_hq5","direction":"IN"}
                """);
        assertEquals("DENIED", denied.path("result").asText());
        assertTrue(denied.path("reason").asText().contains("离线"));

        // 5. 物业工单闭环
        JsonNode order = read(post("/api/eam/facility/work-orders"), """
                {"orderType":"REPAIR","title":"冒烟报修-5F 空调","description":"出风异常，需检修",
                 "buildingId":"bld_demo_hq","floorId":"flr_demo_hq5","locationText":"5F 东侧",
                 "priority":"HIGH","reporterId":"u_smoke","reporterName":"冒烟测试员"}
                """);
        assertEquals("SUBMITTED", order.path("status").asText());
        String orderId = order.path("id").asText();

        JsonNode accepted = read(post("/api/eam/facility/work-orders/" + orderId + "/accept"),
                "{\"assigneeId\":\"p_maint_09\",\"assigneeName\":\"设备班组\"}");
        assertEquals("ACCEPTED", accepted.path("status").asText());

        JsonNode started = read(post("/api/eam/facility/work-orders/" + orderId + "/start"),
                null);
        assertEquals("IN_PROGRESS", started.path("status").asText());

        JsonNode completed = read(post("/api/eam/facility/work-orders/" + orderId + "/complete"),
                "{\"resolution\":\"更换风机轴承\",\"cost\":320.50}");
        assertEquals("COMPLETED", completed.path("status").asText());
        assertEquals(0, completed.path("cost").decimalValue().compareTo(
                new BigDecimal("320.50")));

        JsonNode closed = read(post("/api/eam/facility/work-orders/" + orderId + "/close"),
                "{\"rating\":5,\"remark\":\"处理及时\"}");
        assertEquals("CLOSED", closed.path("status").asText());
        assertEquals(5, closed.path("rating").asInt());

        mockMvc.perform(as(post("/api/eam/facility/work-orders/" + orderId + "/close"),
                        "tnt_demo", "u_eam", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4}"))
                .andExpect(status().isConflict());

        // 6. 能耗分摊：可以生成一次，重复分摊拒绝
        JsonNode allocation = read(post("/api/eam/facility/energy-allocations"),
                "{\"period\":\"2026-12\",\"basis\":\"AREA\"}");
        assertEquals("2026-12", allocation.path("period").asText());
        assertTrue(allocation.path("totalAmount").decimalValue().signum() > 0);
        assertTrue(allocation.path("items").size() >= 4);

        mockMvc.perform(as(post("/api/eam/facility/energy-allocations"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-12\",\"basis\":\"AREA\"}"))
                .andExpect(status().isConflict());

        // 7. 设施总览汇总
        JsonNode overview = read(get("/api/eam/facility/overview?period=2026-12"), null);
        assertEquals(3, overview.path("totals").path("buildings").asInt());
        assertEquals(13, overview.path("totals").path("totalSeats").asInt());
        assertEquals(8, overview.path("totals").path("occupiedSeats").asInt());
        assertTrue(overview.path("totals").path("openWorkOrders").asInt() >= 1);
        assertEquals(0, overview.path("totals").path("energyAmount").decimalValue()
                .compareTo(allocation.path("totalAmount").decimalValue()));
    }

    private JsonNode payload(String eventId, String expectedTopic) throws Exception {
        Map<String, Object> event = jdbc.queryForMap(
                "SELECT topic, payload FROM outbox_event WHERE id = ?", eventId);
        assertEquals(expectedTopic, event.get("topic"));
        return MAPPER.readTree(String.valueOf(event.get("payload"))).path("payload");
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String body) throws Exception {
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
