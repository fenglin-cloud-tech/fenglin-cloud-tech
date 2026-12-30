package com.fenglin.cloud.eventbus;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.eventbus.dao.ProcessedEventStore;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdempotentEventHandlerTest {

    private IdempotentEventHandler handler;

    @BeforeEach
    void setUp() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:consume_" + System.nanoTime()
                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE consumed_event (
                    consumer     VARCHAR(64) NOT NULL,
                    event_id     VARCHAR(40) NOT NULL,
                    processed_at TIMESTAMP   NOT NULL,
                    PRIMARY KEY (consumer, event_id)
                )
                """);
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        handler = new IdempotentEventHandler(new ProcessedEventStore(jdbc), mapper, 3, 0);
    }

    @Test
    void duplicateEventIsSkipped() {
        AtomicInteger counter = new AtomicInteger();
        EventEnvelope envelope = envelope("evt_dup");

        assertTrue(handler.handle("audit-projector", envelope, Map.class, payload -> counter.incrementAndGet()));
        assertEquals(false, handler.handle("audit-projector", envelope, Map.class,
                payload -> counter.incrementAndGet()));
        assertEquals(1, counter.get());
    }

    @Test
    void handlerRetriesUntilSuccess() {
        AtomicInteger attempts = new AtomicInteger();

        boolean processed = handler.handle("audit-projector", envelope("evt_retry"), Map.class, payload -> {
            if (attempts.incrementAndGet() < 3) {
                throw new IllegalStateException("temporary failure");
            }
        });

        assertTrue(processed);
        assertEquals(3, attempts.get());
    }

    @Test
    void handlerThrowsAfterRetriesExhausted() {
        AtomicInteger attempts = new AtomicInteger();

        assertThrows(IllegalStateException.class, () ->
                handler.handle("audit-projector", envelope("evt_fail"), Map.class, payload -> {
                    attempts.incrementAndGet();
                    throw new IllegalStateException("always broken");
                }));
        assertEquals(3, attempts.get());
    }

    private static EventEnvelope envelope(String id) {
        return new EventEnvelope(id, "fl.audit.event", 1, "test", "tnt_demo",
                "u_zhangsan", "张三", "fl-work", "req-1", Instant.now(),
                Map.of("action", "AUTH_LOGIN"));
    }
}
