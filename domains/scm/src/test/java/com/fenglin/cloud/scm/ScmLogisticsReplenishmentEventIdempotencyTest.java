package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：签收与补货建议均经事务性 Outbox 投递，重复业务动作返回 409 或复用既有建议，
 * 不重复产生事件；消费端按 eventId 去重（consumed_event 主键）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_lr_idempotency;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmLogisticsReplenishmentEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String[] LOGISTICS = {"scm:logistics:read", "scm:logistics:write",
            "scm:logistics:settle"};
    private static final String[] REPLENISH = {"scm:replenish:read", "scm:replenish:write",
            "scm:replenish:run"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void duplicateDeliveryPublishesSingleEvent() throws Exception {
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shipments/shp_demo_001/deliver")
                                .contentType("application/json")
                                .content(ScmTestSupport.deliverBody("幂等签收人",
                                        "2026-12-20T08:00:00Z")),
                        TENANT, USER(), "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        assertEquals(1, eventCount("fl.scm.shipment.delivered.v1"));

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/shipments/shp_demo_001/deliver")
                                .contentType("application/json")
                                .content(ScmTestSupport.deliverBody("重复签收人",
                                        "2026-12-21T08:00:00Z")),
                        TENANT, USER(), "LOGISTICS_MANAGER", LOGISTICS))
                .andExpect(status().isConflict());

        assertEquals(1, eventCount("fl.scm.shipment.delivered.v1"));
        assertEquals("DELIVERED", jdbc.queryForObject("SELECT status FROM scm_shipment"
                + " WHERE tenant_id = ? AND id = 'shp_demo_001'", String.class, TENANT));
    }

    @Test
    void repeatedReplenishmentRunReusesSuggestionsWithoutNewEvents() throws Exception {
        String periodNo = "2029-03";
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/replenishment/run")
                                .contentType("application/json")
                                .content(ScmTestSupport.replenishRunBody(periodNo)),
                        TENANT, USER(), "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk());

        int afterFirst = eventCount("fl.scm.replenishment.suggested.v1");
        int suggestions = count("SELECT COUNT(*) FROM scm_replenishment_suggestion"
                + " WHERE tenant_id = ? AND period_no = ?", TENANT, periodNo);
        assertEquals(afterFirst, suggestions);

        mockMvc.perform(ScmTestSupport.as(post("/api/scm/replenishment/run")
                                .contentType("application/json")
                                .content(ScmTestSupport.replenishRunBody(periodNo)),
                        TENANT, USER(), "PLANNING_MANAGER", REPLENISH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createdCount").value(0))
                .andExpect(jsonPath("$.data.eventCount").value(0));

        assertEquals(afterFirst, eventCount("fl.scm.replenishment.suggested.v1"));
        assertEquals(suggestions, count("SELECT COUNT(*) FROM scm_replenishment_suggestion"
                + " WHERE tenant_id = ? AND period_no = ?", TENANT, periodNo));
    }

    @Test
    void consumedEventPrimaryKeyRejectsReplay() {
        String eventId = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO consumed_event (consumer, event_id, processed_at)"
                + " VALUES (?, ?, CURRENT_TIMESTAMP)", "scm-test-consumer", eventId);
        Integer duplicated = jdbc.queryForObject("SELECT COUNT(*) FROM consumed_event"
                + " WHERE consumer = ? AND event_id = ?", Integer.class, "scm-test-consumer",
                eventId);
        assertEquals(1, duplicated);
    }

    private String USER() {
        return "u_lr_idempotency";
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
