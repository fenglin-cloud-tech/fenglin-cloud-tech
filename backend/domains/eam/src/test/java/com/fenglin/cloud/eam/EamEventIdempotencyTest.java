package com.fenglin.cloud.eam;

import java.nio.charset.StandardCharsets;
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

import com.fenglin.cloud.eam.event.EamTopics;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 折旧事件幂等：同一期间重复计提被拒绝，Outbox 中同一事件 topic 只落一条，重复事件不会重复生成凭证。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamEventIdempotencyTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void depreciationRunPublishesSingleEventPerPeriod() throws Exception {
        String body = mockMvc.perform(as(post("/api/eam/depreciation/runs"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-12\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode run = MAPPER.readTree(body).path("data");
        String runId = run.path("id").asText();
        String eventId = run.path("eventId").asText();
        assertTrue(eventId.startsWith("evt_"));

        assertEquals(1, countEvents(EamTopics.DEPRECIATION_RUN), "每个期间只发布一条折旧事件");
        Map<String, Object> event = jdbc.queryForMap(
                "SELECT id, topic, event_type, tenant_id, payload FROM outbox_event WHERE id = ?",
                eventId);
        assertEquals(EamTopics.DEPRECIATION_RUN, event.get("topic"));
        assertEquals(EamTopics.DEPRECIATION_RUN, event.get("event_type"));
        assertEquals("tnt_demo", event.get("tenant_id"));

        JsonNode payload = MAPPER.readTree(String.valueOf(event.get("payload"))).path("payload");
        assertEquals(runId, payload.path("runId").asText());
        assertEquals("2026-12", payload.path("period").asText());
        assertEquals("CNY", payload.path("currency").asText());
        assertEquals(20, payload.path("entryCount").asInt());
        assertEquals(run.path("items").size(), payload.path("lines").size());
        assertEquals("660206", payload.path("lines").get(0).path("expenseAccountCode").asText());
        assertEquals("1602", payload.path("lines").get(0).path("accumulatedAccountCode").asText());

        mockMvc.perform(as(post("/api/eam/depreciation/runs"), "tnt_demo", "u_eam",
                        "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-12\",\"remark\":\"重复计提\"}"))
                .andExpect(status().isConflict());
        assertEquals(1, countEvents(EamTopics.DEPRECIATION_RUN), "重复计提取不得再次发布事件");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM eam_depreciation_run"
                + " WHERE tenant_id = ? AND period_no = ?", Integer.class, "tnt_demo", "2026-12"));
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
