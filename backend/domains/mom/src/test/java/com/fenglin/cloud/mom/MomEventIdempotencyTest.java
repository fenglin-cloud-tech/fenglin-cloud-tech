package com.fenglin.cloud.mom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：重复发布 BOM 与重复下达工单均被拒绝，Outbox 中同一业务事件只落一条。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_event";
    private static final String[] PERMS = MomTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void repeatedBomReleasePublishesSingleEvent() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/boms")
                                .contentType("application/json")
                                .content(MomTestSupport.bomBody("mat_demo_fg", "2026-01-01",
                                        MomTestSupport.bomLine("mat_demo_sf", 1, 0, null, 0))),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String bomId = MomTestSupport.readId(created);

        mockMvc.perform(MomTestSupport.as(post("/api/mom/boms/" + bomId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/boms/" + bomId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isConflict());

        assertEquals(1, eventCount("fl.mom.bom.released.v1"));
        String payload = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE topic = ?",
                String.class, "fl.mom.bom.released.v1");
        JsonNode node = objectMapper.readTree(payload);
        assertEquals(bomId, node.path("payload").path("bomId").asText());
        assertEquals(1, node.path("payload").path("lines").size());
        assertTrue(node.path("payload").path("releasedAt").asText().length() > 10);
    }

    @Test
    void repeatedWorkOrderReleasePublishesSingleEvent() throws Exception {
        MvcResult created = mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders")
                                .contentType("application/json")
                                .content(MomTestSupport.manualWorkOrder("mat_demo_fg",
                                        "plant_demo_001", 3, "2026-12-21", "2026-12-22")),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderId = MomTestSupport.readId(created);

        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders/" + orderId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(MomTestSupport.as(post("/api/mom/production-orders/" + orderId + "/release"),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isConflict());

        assertEquals(1, eventCount("fl.mom.workorder.released.v1"));
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
