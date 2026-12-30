package com.fenglin.cloud.oac;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.expectError;
import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 保管期限：到期提醒覆盖已到期与临期档案，续期延长到期日，未归档档案不可续期。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_archive_retention;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OacArchiveRetentionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void listsExpiredAndExpiringArchives() throws Exception {
        JsonNode reminders = read(mockMvc,
                get("/api/oac/archives/retention-reminders?withinDays=30"), null);
        Map<String, JsonNode> byId = new HashMap<>();
        for (JsonNode item : reminders) {
            byId.put(item.path("recordId").asText(), item);
        }
        assertTrue(byId.containsKey("arc_demo_006"), "已到期档案应出现在提醒中");
        assertEquals("EXPIRED", byId.get("arc_demo_006").path("retentionState").asText());
        assertTrue(byId.get("arc_demo_006").path("daysRemaining").asLong() < 0);
        assertTrue(byId.containsKey("arc_demo_007"), "临期档案应出现在提醒中");
        assertEquals("EXPIRING", byId.get("arc_demo_007").path("retentionState").asText());
        assertEquals("临近到期", byId.get("arc_demo_007").path("retentionStateLabel").asText());
        assertTrue(byId.get("arc_demo_007").path("daysRemaining").asLong() >= 0);
        expectError(mockMvc, get("/api/oac/archives/retention-reminders?withinDays=0"), null, 400);
    }

    @Test
    @Order(2)
    void renewsRetentionAndExtendsExpiry() throws Exception {
        JsonNode before = read(mockMvc, get("/api/oac/archives/arc_demo_006"), null);
        int yearsBefore = before.path("retentionYears").asInt();
        String untilBefore = before.path("retentionUntil").asText();

        JsonNode renewed = read(mockMvc,
                post("/api/oac/archives/arc_demo_006/retention/renew"),
                "{\"additionalYears\":5,\"reason\":\"审计整改延长保管\"}");
        assertEquals(yearsBefore + 5, renewed.path("retentionYears").asInt());
        assertEquals(LocalDate.parse(untilBefore).plusYears(5).toString(),
                renewed.path("retentionUntil").asText());
        assertEquals("ACTIVE", renewed.path("retentionState").asText());

        JsonNode reminders = read(mockMvc,
                get("/api/oac/archives/retention-reminders?withinDays=30"), null);
        for (JsonNode item : reminders) {
            assertTrue(!"arc_demo_006".equals(item.path("recordId").asText()),
                    "续期后不应再出现在近 30 天提醒中");
        }
        expectError(mockMvc, post("/api/oac/archives/arc_demo_005/retention/renew"),
                "{\"additionalYears\":1}", 409);
    }
}
