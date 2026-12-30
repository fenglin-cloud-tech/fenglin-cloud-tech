package com.fenglin.cloud.eam;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设施与空间种子数据：楼宇工位、会议室预约、访客、能耗抄表与分摊、物业工单均有演示数据，
 * 且双租户数据相互独立。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_facility_seed;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamFacilitySeedDataTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void seedCoversSpacesBookingsVisitorsEnergyAndWorkOrders() throws Exception {
        assertEquals(3, read(get("/api/eam/facility/buildings"), "tnt_demo").size());
        assertEquals(4, read(get("/api/eam/facility/floors"), "tnt_demo").size());
        assertEquals(6, read(get("/api/eam/facility/rooms"), "tnt_demo").size());

        JsonNode workstations = read(get("/api/eam/facility/workstations"), "tnt_demo");
        assertEquals(13, workstations.size());
        long occupied = count(workstations, "status", "OCCUPIED");
        long vacant = count(workstations, "status", "VACANT");
        long maintenance = count(workstations, "status", "MAINTENANCE");
        assertEquals(7, occupied);
        assertEquals(5, vacant);
        assertEquals(1, maintenance);

        JsonNode occupancy = read(get("/api/eam/facility/occupancy"), "tnt_demo");
        assertEquals(13, occupancy.path("totalSeats").asInt());
        assertEquals(7, occupancy.path("occupiedSeats").asInt());
        assertEquals(0, occupancy.path("occupancyRate").decimalValue()
                .compareTo(new BigDecimal("0.5385")));

        assertEquals(4, read(get("/api/eam/facility/meeting-rooms"), "tnt_demo").size());
        JsonNode bookings = read(get("/api/eam/facility/bookings?size=50"), "tnt_demo");
        assertEquals(4, bookings.path("total").asInt());
        assertEquals(2, count(bookings.path("items"), "status", "BOOKED"));
        assertEquals(1, count(bookings.path("items"), "status", "FINISHED"));
        assertEquals(1, count(bookings.path("items"), "status", "CANCELLED"));

        JsonNode visitors = read(get("/api/eam/facility/visitors"), "tnt_demo");
        assertEquals(4, visitors.path("total").asInt());
        assertEquals(1, count(visitors.path("items"), "status", "PENDING"));
        assertEquals(1, count(visitors.path("items"), "status", "REGISTERED"));
        assertEquals(1, count(visitors.path("items"), "status", "CHECKED_OUT"));
        assertEquals(1, count(visitors.path("items"), "status", "CANCELLED"));

        assertEquals(4, read(get("/api/eam/facility/access-rules"), "tnt_demo").size());
        assertEquals(3, read(get("/api/eam/facility/access-records"), "tnt_demo")
                .path("total").asInt());
        assertEquals(1, count(read(get("/api/eam/facility/access-records?result=DENIED"),
                "tnt_demo").path("items"), "result", "DENIED"));

        assertEquals(4, read(get("/api/eam/facility/energy-meters"), "tnt_demo").size());
        assertEquals(7, read(get("/api/eam/facility/energy-readings"), "tnt_demo").size());
        assertEquals(3, read(get("/api/eam/facility/energy-readings?period=2026-11"),
                "tnt_demo").size());
        assertEquals(4, read(get("/api/eam/facility/energy-readings?period=2026-12"),
                "tnt_demo").size());

        JsonNode allocations = read(
                get("/api/eam/facility/energy-allocations?period=2026-11"), "tnt_demo");
        assertEquals(5, allocations.size());
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode item : allocations) {
            total = total.add(item.path("allocatedAmount").decimalValue());
        }
        assertEquals(0, total.compareTo(new BigDecimal("12275.00")));

        JsonNode orders = read(get("/api/eam/facility/work-orders?size=50"), "tnt_demo");
        assertEquals(5, orders.path("total").asInt());
        assertEquals(1, count(orders.path("items"), "status", "SUBMITTED"));
        assertEquals(1, count(orders.path("items"), "status", "ACCEPTED"));
        assertEquals(1, count(orders.path("items"), "status", "IN_PROGRESS"));
        assertEquals(1, count(orders.path("items"), "status", "COMPLETED"));
        assertEquals(1, count(orders.path("items"), "status", "CLOSED"));

        assertTrue(read(get("/api/eam/facility/buildings"), "tnt_second").size() == 1);
        assertTrue(read(get("/api/eam/facility/work-orders"), "tnt_second")
                .path("total").asInt() == 1);
    }

    private long count(JsonNode items, String field, String value) {
        long count = 0;
        for (JsonNode item : items) {
            if (value.equals(item.path(field).asText())) {
                count++;
            }
        }
        return count;
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String tenantId) throws Exception {
        var request = as(builder, tenantId, "u_" + tenantId, "TENANT_ADMIN",
                EamTestSupport.ALL_PERMISSIONS);
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
