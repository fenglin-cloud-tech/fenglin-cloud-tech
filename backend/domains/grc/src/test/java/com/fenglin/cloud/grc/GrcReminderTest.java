package com.fenglin.cloud.grc;

import java.nio.charset.StandardCharsets;
import java.util.Set;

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

import com.fenglin.cloud.grc.event.GrcTopics;

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 到期/续签提醒：临近到期合同扫描生成提醒、重复扫描幂等、续签事件只发一次、提醒已读。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_reminder;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcReminderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void expiringContractsGenerateIdempotentReminders() throws Exception {
        GrcTestSupport.alignExpiringContractDates(jdbc);
        JsonNode expiring = read(get("/api/grc/contracts?expiringInDays=30"), null);
        assertEquals(3, expiring.path("total").asInt(), "3 份合同将在 30 天内到期");
        for (JsonNode item : expiring.path("items")) {
            assertTrue(Set.of("ctr_demo_005", "ctr_demo_006", "ctr_demo_007")
                    .contains(item.path("id").asText()));
        }

        JsonNode scan = read(post("/api/grc/reminders/scan"), "{\"withinDays\":30}");
        assertEquals(3, scan.path("contractCount").asInt());
        assertEquals(5, scan.path("generated").asInt(), "3 条续签提醒 + 2 条里程碑提醒");
        assertEquals(5, scan.path("reminders").size());

        JsonNode renewals = read(get("/api/grc/reminders?type=RENEWAL&status=PENDING"), null);
        assertEquals(3, renewals.size());
        for (JsonNode reminder : renewals) {
            assertEquals("续签提醒", reminder.path("reminderTypeLabel").asText());
            assertTrue(reminder.path("eventId").asText().startsWith("evt_"),
                    "续签提醒应关联 renewal.due 事件");
        }
        assertEquals(3, countEvents(GrcTopics.RENEWAL_DUE), "每份到期合同只发布一条续签事件");

        JsonNode repeat = read(post("/api/grc/reminders/scan"), "{\"withinDays\":30}");
        assertEquals(3, repeat.path("contractCount").asInt());
        assertEquals(0, repeat.path("generated").asInt(), "重复扫描不得重复生成提醒");
        assertEquals(3, countEvents(GrcTopics.RENEWAL_DUE));

        JsonNode detail = read(get("/api/grc/contracts/ctr_demo_006"), null);
        assertEquals(2, detail.path("reminders").size(), "到期提醒 + 里程碑提醒");
        boolean hasRenewal = false;
        for (JsonNode reminder : detail.path("reminders")) {
            if ("RENEWAL".equals(reminder.path("reminderType").asText())) {
                hasRenewal = true;
            }
        }
        assertTrue(hasRenewal);

        String reminderId = renewals.get(0).path("id").asText();
        JsonNode read = read(post("/api/grc/reminders/" + reminderId + "/read"), null);
        assertEquals("READ", read.path("status").asText());
        JsonNode pending = read(get("/api/grc/reminders?type=RENEWAL&status=PENDING"), null);
        assertEquals(2, pending.size());
    }

    @Test
    void milestonesCanBeMaintainedAndCompleted() throws Exception {
        JsonNode created = read(post("/api/grc/contracts/ctr_demo_005/milestones"), """
                {"name":"第二批终端交付","sequence":20,"dueDate":"2026-12-25",
                 "owner":"销售中心","amount":200000,"remark":"追加交付"}
                """);
        assertEquals("PENDING", created.path("status").asText());
        String milestoneId = created.path("id").asText();

        JsonNode completed = read(post("/api/grc/contracts/ctr_demo_005/milestones/"
                + milestoneId + "/complete"), "{\"remark\":\"客户签收\"}");
        assertEquals("DONE", completed.path("status").asText());
        assertTrue(completed.path("completedAt").asText() != null
                && !completed.path("completedAt").isNull());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_005/milestones/" + milestoneId
                        + "/complete"), "tnt_demo", "u_grc", "TENANT_ADMIN",
                        GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());

        JsonNode milestones = read(get("/api/grc/contracts/ctr_demo_005/milestones"), null);
        assertEquals(2, milestones.size());
        assertEquals(2, read(get("/api/grc/contracts/ctr_demo_005"), null)
                .path("contract").path("milestoneCount").asInt());
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String body) throws Exception {
        var request = as(builder, "tnt_demo", "u_grc", "TENANT_ADMIN",
                GrcTestSupport.ALL_PERMISSIONS);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
