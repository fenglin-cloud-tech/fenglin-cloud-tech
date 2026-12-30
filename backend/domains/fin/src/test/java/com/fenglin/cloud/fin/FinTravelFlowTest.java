package com.fenglin.cloud.fin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.YearMonth;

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

import com.fenglin.cloud.fin.event.FinTopics;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.MANAGER;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.bookingBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.bookingChangeBody;
import static com.fenglin.cloud.fin.FinTravelTreasuryTestSupport.travelRequestBody;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 商旅与差旅：申请 → 审批 → 协议价预订 → 改签 → 月度对账 → 回写待报销单。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_travel_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinTravelFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void travelRequestApprovalBookingAndMonthlyReconciliation() throws Exception {
        JsonNode created = json(as(post("/api/fin/travel/requests"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(travelRequestBody("北京", "T1", "2026-12-20", "2026-12-22", "P6")), 200);
        String requestId = created.path("data").path("id").asText();
        assertEquals("DRAFT", created.path("data").path("status").asText());
        assertEquals(3, created.path("data").path("days").asInt());
        assertEquals(1860.0, created.path("data").path("estimatedAmount").asDouble(), 0.0001);

        mockMvc.perform(as(post("/api/fin/travel/requests/" + requestId + "/approve"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        json(as(post("/api/fin/travel/requests/" + requestId + "/submit"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        JsonNode approved = json(as(post("/api/fin/travel/requests/" + requestId + "/approve"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("APPROVED", approved.path("data").path("status").asText());
        mockMvc.perform(as(post("/api/fin/travel/requests/" + requestId + "/approve"), "tnt_demo",
                        MANAGER, ALL_PERMISSIONS))
                .andExpect(status().isConflict());
        assertEquals(1, count("SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                FinTopics.TRAVEL_APPROVED, "%" + requestId + "%"));

        JsonNode booking = json(as(post("/api/fin/travel/bookings"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(bookingBody(requestId, "FLIGHT", "SUP-AIR-01", "北京", "P6", 1)), 200);
        assertTrue(booking.path("data").path("agreementPrice").asBoolean());
        assertEquals(1200.0, booking.path("data").path("unitPrice").asDouble(), 0.0001);
        assertEquals(1200.0, booking.path("data").path("amount").asDouble(), 0.0001);
        assertEquals("BOOKED", booking.path("data").path("status").asText());
        String bookingId = booking.path("data").path("id").asText();

        JsonNode changed = json(as(post("/api/fin/travel/bookings/" + bookingId + "/change"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(bookingChangeBody(2)), 200);
        assertEquals("CHANGED", changed.path("data").path("status").asText());
        assertEquals(1, changed.path("data").path("changeCount").asInt());
        assertEquals(2400.0, changed.path("data").path("amount").asDouble(), 0.0001);

        String periodNo = YearMonth.now().toString();
        Timestamp start = Timestamp.valueOf(YearMonth.now().atDay(1).atStartOfDay());
        Timestamp end = Timestamp.valueOf(YearMonth.now().plusMonths(1).atDay(1).atStartOfDay());
        BigDecimal expectedTotal = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM fin_travel_booking
                WHERE tenant_id = 'tnt_demo' AND status IN ('BOOKED', 'CHANGED')
                  AND booked_at >= ? AND booked_at < ?
                """, BigDecimal.class, start, end);
        Integer expectedCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_travel_booking
                WHERE tenant_id = 'tnt_demo' AND status IN ('BOOKED', 'CHANGED')
                  AND booked_at >= ? AND booked_at < ?
                """, Integer.class, start, end);

        JsonNode statement = json(as(post("/api/fin/travel/statements/generate"), "tnt_demo",
                ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"periodNo\":\"" + periodNo + "\",\"remark\":\"月度对账\"}"), 200);
        String statementId = statement.path("data").path("id").asText();
        assertEquals("DRAFT", statement.path("data").path("status").asText());
        assertEquals(expectedCount, statement.path("data").path("bookingCount").asInt());
        assertEquals(expectedTotal.doubleValue(),
                statement.path("data").path("totalAmount").asDouble(), 0.0001);
        assertFalse(statement.path("data").path("lines").isEmpty());

        JsonNode confirmed = json(as(post("/api/fin/travel/statements/" + statementId + "/confirm"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals("CONFIRMED", confirmed.path("data").path("status").asText());
        assertEquals(expectedCount, confirmed.path("data").path("pendingClaimCount").asInt());

        JsonNode pending = json(as(get("/api/fin/travel/expense-pending?statementId=" + statementId),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(expectedCount, pending.path("data").path("total").asInt());
        assertEquals(expectedTotal.doubleValue(),
                pending.path("data").path("totalAmount").asDouble(), 0.0001);
        assertEquals("PENDING", pending.path("data").path("items").get(0).path("status").asText());

        JsonNode repeated = json(as(post("/api/fin/travel/statements/" + statementId + "/confirm"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS), 200);
        assertEquals(expectedCount, repeated.path("data").path("pendingClaimCount").asInt());
        assertEquals(expectedCount, count("SELECT COUNT(*) FROM fin_travel_expense_pending"
                + " WHERE statement_id = ?", statementId));
    }

    @Test
    void rejectAndCancelRulesAreEnforced() throws Exception {
        JsonNode created = json(as(post("/api/fin/travel/requests"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(travelRequestBody("上海", "T1", "2026-12-25", "2026-12-26", "P6")), 200);
        String requestId = created.path("data").path("id").asText();
        json(as(post("/api/fin/travel/requests/" + requestId + "/submit"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS), 200);
        JsonNode rejected = json(as(post("/api/fin/travel/requests/" + requestId + "/reject"),
                "tnt_demo", MANAGER, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"行程冲突\"}"), 200);
        assertEquals("REJECTED", rejected.path("data").path("status").asText());
        assertEquals("行程冲突", rejected.path("data").path("rejectReason").asText());

        mockMvc.perform(as(post("/api/fin/travel/requests/tr_demo_0001/cancel"), "tnt_demo",
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isConflict());

        JsonNode booking = json(as(post("/api/fin/travel/bookings"), "tnt_demo", ACCOUNTANT,
                ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(bookingBody("tr_demo_0001", "HOTEL", null, "北京", "P6", 1)), 200);
        String bookingId = booking.path("data").path("id").asText();
        JsonNode cancelled = json(as(post("/api/fin/travel/bookings/" + bookingId + "/cancel"),
                "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"行程变更\"}"), 200);
        assertEquals("CANCELLED", cancelled.path("data").path("status").asText());

        JsonNode lookup = json(as(get("/api/fin/travel/standards/lookup?grade=P6&cityTier=T1"
                + "&season=NORMAL&days=3"), "tnt_demo", ACCOUNTANT, ALL_PERMISSIONS), 200);
        assertEquals(1200.0, lookup.path("data").path("hotelEstimate").asDouble(), 0.0001);
        assertEquals(360.0, lookup.path("data").path("mealEstimate").asDouble(), 0.0001);
        assertEquals(1860.0, lookup.path("data").path("estimatedAmount").asDouble(), 0.0001);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private JsonNode json(MockHttpServletRequestBuilder builder, int expectedStatus)
            throws Exception {
        String body = mockMvc.perform(builder)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(body);
    }
}
