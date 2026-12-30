package com.fenglin.cloud.ai;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.ai.event.AiEventConsumer;

import static com.fenglin.cloud.ai.AiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 事件消费幂等：数据域指标变更重复投递只投影一次，跨租户事件拒绝。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai_event;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AiEventIdempotencyTest {

    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void duplicateMetricChangedEventIsProjectedOnce() throws Exception {
        String eventId = "evt_aimetric000000000001";
        String envelope = """
                {"eventId":"%s","eventType":"fl.bi.metric.changed.v1","schemaVersion":1,
                 "source":"fl-biz-bi","tenantId":"%s","actorId":"u_bi_metric",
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

        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_metric_projection WHERE event_id = ?
                """, Integer.class, eventId));
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM consumed_event WHERE consumer = ? AND event_id = ?
                """, Integer.class, AiEventConsumer.CONSUMER, eventId));
        assertEquals(2, jdbc.queryForObject("""
                SELECT source_version FROM ai_assistant_catalog
                WHERE tenant_id = ? AND code = 'metric_revenue'
                """, Integer.class, TENANT));
    }

    @Test
    void crossTenantEventIsRejected() throws Exception {
        String envelope = """
                {"eventId":"evt_aicross000000000001","eventType":"fl.bi.metric.changed.v1",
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

    @Test
    void repeatedReviewOfSameCaseIsRejected() throws Exception {
        mockMvc.perform(as(post("/api/ai/audit/cases/case_demo_inv_001/review")
                                .contentType("application/json")
                                .content("{\"decision\":\"REJECT\",\"comment\":\"票据不合规\"}"),
                        TENANT, "u_ai_event", "FINANCE_MANAGER",
                        AiTestSupport.ALL_PERMISSIONS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCase.status").value("REJECTED"));

        mockMvc.perform(as(post("/api/ai/audit/cases/case_demo_inv_001/review")
                                .contentType("application/json")
                                .content("{\"decision\":\"CONFIRM\"}"),
                        TENANT, "u_ai_event", "FINANCE_MANAGER",
                        AiTestSupport.ALL_PERMISSIONS.split(",")))
                .andExpect(status().isConflict());
    }
}
