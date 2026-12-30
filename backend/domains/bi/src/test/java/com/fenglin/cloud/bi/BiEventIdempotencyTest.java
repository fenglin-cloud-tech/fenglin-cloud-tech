package com.fenglin.cloud.bi;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.bi.event.BiEventConsumer;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件幂等：重复发布/无口径变化不重复投递；消费端按 eventId 去重且拒绝跨租户事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_event";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedPublishAndUnchangedMetricDoNotDuplicateEvents() throws Exception {
        String dashboardId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/dashboards")
                                .contentType("application/json")
                                .content(BiTestSupport.dashboardBody("事件驾驶舱", "SUM", "region")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/bi/dashboards/" + dashboardId + "/publish"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk());
        assertEquals(1, eventCount("fl.bi.dashboard.published.v1"));

        String metricId = BiTestSupport.readId(mockMvc.perform(as(post("/api/bi/metrics")
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_event_idem", "事件指标",
                                        "SUM(revenue_amount)", "事件口径")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk()).andReturn());
        mockMvc.perform(as(put("/api/bi/metrics/" + metricId)
                                .contentType("application/json")
                                .content(BiTestSupport.metricBody("metric_event_idem", "事件指标",
                                        "SUM(revenue_amount)", "事件口径")),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk());
        assertEquals(1, eventCount("fl.bi.metric.changed.v1"));
    }

    @Test
    void duplicateInternalMetricEventIsProjectedOnce() throws Exception {
        String eventId = "evt_bi_idem_000000000001";
        String envelope = """
                {"eventId":"%s","eventType":"fl.bi.metric.changed.v1","schemaVersion":1,
                 "source":"fl-biz-bi","tenantId":"%s","actorId":"u_bi_event",
                 "occurredAt":"%s","payload":{"metricId":"mtc_revenue_tnt_demo",
                 "metricCode":"metric_revenue","version":2}}
                """.formatted(eventId, TENANT, Instant.now());
        mockMvc.perform(as(post("/internal/events")
                                .contentType("application/json")
                                .header("X-FL-Event-Topic", "fl.bi.metric.changed.v1")
                                .content(envelope),
                        TENANT, "event-relay", "EVENT_RELAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(true))
                .andExpect(jsonPath("$.data.duplicated").value(false));

        mockMvc.perform(as(post("/internal/events")
                                .contentType("application/json")
                                .header("X-FL-Event-Topic", "fl.bi.metric.changed.v1")
                                .content(envelope),
                        TENANT, "event-relay", "EVENT_RELAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handled").value(false))
                .andExpect(jsonPath("$.data.duplicated").value(true));

        Integer projections = jdbc.queryForObject(
                "SELECT COUNT(*) FROM bi_metric_projection WHERE event_id = ?", Integer.class,
                eventId);
        assertEquals(1, projections);
        Integer consumed = jdbc.queryForObject(
                "SELECT COUNT(*) FROM consumed_event WHERE consumer = ? AND event_id = ?",
                Integer.class, BiEventConsumer.CONSUMER, eventId);
        assertEquals(1, consumed);
    }

    @Test
    void crossTenantEventIsRejected() throws Exception {
        String envelope = """
                {"eventId":"evt_bi_cross_000000000001","eventType":"fl.bi.metric.changed.v1",
                 "schemaVersion":1,"source":"fl-biz-bi","tenantId":"tnt_second",
                 "occurredAt":"%s","payload":{"metricId":"mtc_revenue_tnt_second",
                 "metricCode":"metric_revenue","version":1}}
                """.formatted(Instant.now());
        mockMvc.perform(as(post("/internal/events")
                                .contentType("application/json")
                                .content(envelope),
                        TENANT, "event-relay", "EVENT_RELAY"))
                .andExpect(status().isBadRequest());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
