package com.fenglin.cloud.grc;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.grc.event.GrcTopics;

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 合同事件幂等：created/approved/signed/terminated 每个关键节点只落一条 Outbox，
 * 重复流转被状态机拒绝；renewal.due 按合同与到期日去重。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcEventIdempotencyTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void lifecycleTransitionsPublishSingleEventEach() throws Exception {
        GrcTestSupport.alignExpiringContractDates(jdbc);
        JsonNode created = read(post("/api/grc/contracts"), """
                {"name":"事件幂等测试合同","typeId":"typ_purchase",
                 "counterpartyId":"cp_demo_supplier_a","amount":750000,
                 "startDate":"2027-01-01","endDate":"2027-12-31"}
                """);
        String contractId = created.path("id").asText();
        assertEquals(1, countEvents(GrcTopics.CONTRACT_CREATED));

        Map<String, Object> event = jdbc.queryForMap(
                "SELECT id, topic, event_type, tenant_id, payload FROM outbox_event WHERE topic = ?",
                GrcTopics.CONTRACT_CREATED);
        assertEquals(GrcTopics.CONTRACT_CREATED, event.get("event_type"));
        assertEquals("tnt_demo", event.get("tenant_id"));
        JsonNode payload = MAPPER.readTree(String.valueOf(event.get("payload"))).path("payload");
        assertEquals(contractId, payload.path("contractId").asText());
        assertEquals("CNY", payload.path("currency").asText());
        assertEquals("DRAFT", payload.path("status").asText());
        assertEquals("采购合同", payload.path("typeName").asText());

        read(post("/api/grc/contracts/" + contractId + "/submit"), "{}");
        mockMvc.perform(as(post("/api/grc/contracts/" + contractId + "/submit"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, countApprovals(contractId));

        read(post("/api/grc/contracts/" + contractId + "/approve"), "{\"decision\":\"APPROVE\"}");
        mockMvc.perform(as(post("/api/grc/contracts/" + contractId + "/approve"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isConflict());
        assertEquals(1, countEvents(GrcTopics.CONTRACT_APPROVED));
        assertEquals(2, countApprovals(contractId), "提交 + 审批两条记录");

        read(post("/api/grc/contracts/" + contractId + "/sign"),
                "{\"signType\":\"INTERNAL\",\"signerName\":\"合同测试用户\"}");
        mockMvc.perform(as(post("/api/grc/contracts/" + contractId + "/sign"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signType\":\"INTERNAL\"}"))
                .andExpect(status().isConflict());
        assertEquals(1, countEvents(GrcTopics.CONTRACT_SIGNED));
        assertEquals(1, countSignatures(contractId));

        read(post("/api/grc/contracts/" + contractId + "/terminate"),
                "{\"reason\":\"测试终止\"}");
        mockMvc.perform(as(post("/api/grc/contracts/" + contractId + "/terminate"), "tnt_demo",
                        "u_grc", "TENANT_ADMIN", GrcTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, countEvents(GrcTopics.CONTRACT_TERMINATED));

        read(post("/api/grc/reminders/scan"), "{\"withinDays\":30}");
        read(post("/api/grc/reminders/scan"), "{\"withinDays\":30}");
        assertEquals(3, countEvents(GrcTopics.RENEWAL_DUE), "续签提醒事件按合同去重");
    }

    private int countEvents(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private int countApprovals(String contractId) {
        Integer value = jdbc.queryForObject(
                "SELECT COUNT(*) FROM grc_contract_approval WHERE tenant_id = ? AND contract_id = ?",
                Integer.class, "tnt_demo", contractId);
        return value == null ? 0 : value;
    }

    private int countSignatures(String contractId) {
        Integer value = jdbc.queryForObject(
                "SELECT COUNT(*) FROM grc_contract_signature WHERE tenant_id = ? AND contract_id = ?",
                Integer.class, "tnt_demo", contractId);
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
