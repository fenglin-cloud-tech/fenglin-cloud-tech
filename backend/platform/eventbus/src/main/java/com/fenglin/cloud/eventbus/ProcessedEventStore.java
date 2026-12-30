package com.fenglin.cloud.eventbus;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * 消费幂等存储：按 (consumer, event_id) 去重，重复投递直接跳过。
 */
public class ProcessedEventStore {

    private final JdbcTemplate jdbc;

    public ProcessedEventStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(String consumer, String eventId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM consumed_event WHERE consumer = ? AND event_id = ?
                """, Long.class, consumer, eventId);
        return count != null && count > 0;
    }

    /**
     * 记录已消费事件。使用 {@code ON CONFLICT DO NOTHING} 而不是捕获唯一键异常：
     * PostgreSQL 在唯一键冲突后会把整个事务置为 aborted，后续语句全部失败
     * （压测表现为 {@code current transaction is aborted} 的 500）。冲突由主键兜底跳过。
     *
     * @return true 表示本次写入成功，false 表示并发下已被其他消费者写入
     */
    public boolean mark(String consumer, String eventId) {
        return jdbc.update("""
                INSERT INTO consumed_event (consumer, event_id, processed_at) VALUES (?, ?, ?)
                ON CONFLICT DO NOTHING
                """, consumer, eventId, Timestamp.from(Instant.now())) > 0;
    }
}
