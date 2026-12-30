package com.fenglin.cloud.eventbus;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.eventbus.dao.OutboxStore;
import com.fenglin.cloud.eventbus.event.OutboxDispatcher;
import com.fenglin.cloud.eventbus.event.OutboxRelay;
import com.fenglin.cloud.eventbus.event.RoutingOutboxDispatcher;
import com.fenglin.cloud.eventbus.service.AuditEventDispatcher;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.EventTransport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分片中继的并发排空与积压回压：
 * ① N 个分片线程并行排空同一张 Outbox，全部投递且不重复；
 * ② 同一租户的事件保持先后顺序（分片键 = hash(tenant_id)）；
 * ③ 存在积压时，新事件写入（业务写链路）不被排空拖慢。
 */
class OutboxRelayShardingTest {

    private JdbcTemplate jdbc;
    private OutboxStore store;
    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:relay_shard_" + System.nanoTime()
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
        jdbc.execute("CREATE INDEX idx_outbox_pending ON outbox_event (status, next_attempt_at)");
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        store = new OutboxStore(jdbc, mapper, event -> { }, 8, Duration.ZERO);
    }

    @AfterEach
    void tearDown() {
        if (relay != null) {
            relay.stop();
        }
    }

    @Test
    void shardedWorkersDrainAllEventsExactlyOnceAndKeepTenantOrder() {
        int perTenant = 300;
        for (int seq = 0; seq < perTenant; seq++) {
            append("tnt_a", seq);
            append("tnt_b", seq);
        }

        List<String> delivered = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger duplicated = new AtomicInteger();
        EventTransport transport = message -> {
            String tenant = message.tenantId();
            String marker = message.payload().split("\"seq\":")[1].split("}")[0];
            String key = tenant + ":" + marker;
            if (delivered.contains(key)) {
                duplicated.incrementAndGet();
            }
            delivered.add(key);
        };
        relay = relay(transport, 2, 50, 5, 0);
        relay.start();

        waitUntil(() -> count("SENT") == perTenant * 2, 20_000);

        assertEquals(perTenant * 2, delivered.size(), "每个事件都必须投递一次");
        assertEquals(0, duplicated.get(), "至少一次投递下不应出现重复投递");
        assertEquals(0, count("PENDING"));
        assertEquals(0, count("SENDING"));

        for (String tenant : List.of("tnt_a", "tnt_b")) {
            List<Integer> order = delivered.stream()
                    .filter(key -> key.startsWith(tenant + ":"))
                    .map(key -> Integer.parseInt(key.substring(tenant.length() + 1)))
                    .toList();
            assertEquals(perTenant, order.size());
            List<Integer> expected = new ArrayList<>();
            for (int i = 0; i < perTenant; i++) {
                expected.add(i);
            }
            assertEquals(expected, order, "同一租户事件必须保持写入顺序：" + tenant);
        }
    }

    @Test
    void backlogDoesNotSlowBusinessAppends() {
        // 预置 2,000 条积压，并让投递端每条约 1ms，模拟订阅方慢
        for (int i = 0; i < 2_000; i++) {
            append(i % 2 == 0 ? "tnt_a" : "tnt_b", i);
        }
        EventTransport slowTransport = message -> {
            try {
                Thread.sleep(1);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        };
        relay = relay(slowTransport, 2, 50, 5, 0);
        relay.start();

        long worst = 0;
        long total = 0;
        int samples = 100;
        for (int i = 0; i < samples; i++) {
            long start = System.nanoTime();
            store.append("fl.expense.report.submitted", envelope("evt_app_" + i, "tnt_app", i));
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            worst = Math.max(worst, elapsedMs);
            total += elapsedMs;
        }

        assertEquals(samples, jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE tenant_id = 'tnt_app'", Integer.class),
                "积压期间业务写入不得丢失");
        assertTrue(total / samples < 100, "积压期间平均写入耗时应保持在百毫秒内，实测均值="
                + (total / samples) + "ms");
        assertTrue(worst < 2_000, "积压期间单次写入不应被排空长时间阻塞，实测最差=" + worst + "ms");
    }

    private OutboxRelay relay(EventTransport transport, int workers, int batch, long poll,
                              long initialDelay) {
        OutboxDispatcher dispatcher = new RoutingOutboxDispatcher(
                new AuditEventDispatcher("", new ObjectMapper()), transport);
        return new OutboxRelay(store, dispatcher, false, batch, Duration.ofMinutes(5),
                workers, poll, initialDelay, 60_000);
    }

    private void append(String tenantId, int seq) {
        store.append("fl.expense.report.submitted", envelope("evt_" + tenantId + "_" + seq,
                tenantId, seq));
    }

    private static EventEnvelope envelope(String id, String tenantId, int seq) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("seq", seq);
        return new EventEnvelope(id, "fl.expense.report.submitted", 1, "test", tenantId,
                "u_zhangsan", "张三", "fl-work", "req-1", Instant.now(), payload);
    }

    private int count(String status) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE status = ?", Integer.class, status);
        return count == null ? 0 : count;
    }

    private static void waitUntil(BooleanSupplier condition, long timeoutMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        assertTrue(condition.getAsBoolean(), "等待超时：" + timeoutMillis + "ms");
    }
}
