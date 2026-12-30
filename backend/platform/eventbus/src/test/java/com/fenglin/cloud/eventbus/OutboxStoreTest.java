package com.fenglin.cloud.eventbus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.eventbus.dao.OutboxStore;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.OutboxMessage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutboxStoreTest {

    private JdbcTemplate jdbc;
    private OutboxStore store;

    @BeforeEach
    void setUp() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:outbox_" + System.nanoTime()
                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE outbox_event (
                    id              VARCHAR(40)  PRIMARY KEY,
                    topic           VARCHAR(128) NOT NULL,
                    event_type      VARCHAR(64)  NOT NULL,
                    tenant_id       VARCHAR(32),
                    payload         VARCHAR(8000) NOT NULL,
                    status          VARCHAR(16)  NOT NULL,
                    attempts        INT          NOT NULL,
                    next_attempt_at TIMESTAMP    NOT NULL,
                    last_error      VARCHAR(500),
                    created_at      TIMESTAMP    NOT NULL,
                    updated_at      TIMESTAMP    NOT NULL
                )
                """);
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        store = new OutboxStore(jdbc, mapper, event -> { }, 2, Duration.ZERO);
    }

    @Test
    void appendAndClaimMovesPendingToSending() {
        store.append("fl.expense.report.submitted", envelope("evt_1"));

        assertEquals(1, store.countByStatus("PENDING"));
        List<OutboxMessage> claimed = store.claim(10);

        assertEquals(1, claimed.size());
        assertEquals("evt_1", claimed.get(0).id());
        assertEquals("fl.expense.report.submitted", claimed.get(0).topic());
        assertTrue(claimed.get(0).payload().contains("fl.expense.report.submitted"));
        assertEquals(0, store.claim(10).size(), "同一行不应被重复抢占");
    }

    @Test
    void markSentFinishesMessage() {
        store.append("fl.audit.event", envelope("evt_2"));
        OutboxMessage message = store.claim(1).get(0);

        store.markSent(message.id());

        assertEquals(1, store.countByStatus("SENT"));
        assertFalse(store.findPending(message.id()).isPresent());
    }

    @Test
    void failedMessageRetriesThenBecomesDead() {
        store.append("fl.audit.event", envelope("evt_3"));
        OutboxMessage first = store.claim(1).get(0);
        store.markFailed(first.id(), first.attempts(), "boom");

        assertEquals(1, store.countByStatus("PENDING"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT attempts FROM outbox_event WHERE id = 'evt_3'", Integer.class));

        OutboxMessage second = store.claim(1).get(0);
        store.markFailed(second.id(), second.attempts(), "boom again");

        assertEquals(1, store.countByStatus("DEAD"), "达到最大尝试次数后应转为 DEAD");
    }

    @Test
    void shardedClaimOnlyReturnsRowsOfItsOwnShard() {
        for (int i = 0; i < 40; i++) {
            store.append("fl.expense.report.submitted", envelopeWithTenant("evt_" + i,
                    i % 2 == 0 ? "tnt_a" : "tnt_b"));
        }

        List<OutboxMessage> shard0 = store.claim(100, 0, 2);
        List<OutboxMessage> shard1 = store.claim(100, 1, 2);

        assertFalse(shard0.isEmpty());
        assertFalse(shard1.isEmpty());
        assertEquals(40, shard0.size() + shard1.size(), "两个分片应恰好覆盖全部待投递事件");
        for (int shard = 0; shard < 2; shard++) {
            List<OutboxMessage> claimed = shard == 0 ? shard0 : shard1;
            for (OutboxMessage message : claimed) {
                assertEquals(shard, OutboxStore.shardOf(message.tenantId(), 2),
                        "分片 " + shard + " 不应领到其它分片的租户事件");
            }
        }
    }

    @Test
    void markSentBatchFinishesAllMessagesInOneStatement() {
        for (int i = 0; i < 25; i++) {
            store.append("fl.audit.event", envelope("evt_batch_" + i));
        }
        List<OutboxMessage> claimed = store.claim(25);
        assertEquals(25, claimed.size());

        int updated = store.markSentBatch(claimed.stream().map(OutboxMessage::id).toList());

        assertEquals(25, updated);
        assertEquals(25, store.countByStatus("SENT"));
        assertEquals(0, store.countByStatus("SENDING"));
    }

    private static EventEnvelope envelopeWithTenant(String id, String tenantId) {
        return new EventEnvelope(id, "fl.expense.report.submitted", 1, "test", tenantId,
                "u_zhangsan", "张三", "fl-work", "req-1", Instant.parse("2026-12-17T00:00:00Z"),
                Map.of("reportId", "exp_1"));
    }

    private static EventEnvelope envelope(String id) {
        return new EventEnvelope(id, "fl.expense.report.submitted", 1, "test", "tnt_demo",
                "u_zhangsan", "张三", "fl-work", "req-1", Instant.parse("2026-12-17T00:00:00Z"),
                Map.of("reportId", "exp_1"));
    }
}
