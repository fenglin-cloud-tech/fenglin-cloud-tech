package com.fenglin.cloud.integration.sync;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.support.Ids;

/**
 * 环回抑制（设计 02 §6.3）：平台回写对端时登记 sourceEventId 与内容哈希，
 * 对端在窗口内回传同源数据时直接丢弃，避免双向同步死循环。
 */
@Component
public class LoopSuppressor {

    private final JdbcTemplate jdbc;

    public LoopSuppressor(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean suppressed(String tenantId, String instanceId, String objectCode,
                              String externalId, String sourceEventId, String contentHash) {
        Instant now = Instant.now();
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM loop_suppression
                         WHERE tenant_id = ? AND instance_id = ? AND object_code = ?
                           AND external_id = ? AND expires_at > ?
                           AND (content_hash = ?
                                OR (source_event_id IS NOT NULL AND source_event_id = ?))
                        """, Long.class, tenantId, instanceId, objectCode, externalId,
                Timestamp.from(now), contentHash, sourceEventId);
        return count != null && count > 0;
    }

    public void register(String tenantId, String instanceId, String objectCode,
                         String externalId, String sourceEventId, String contentHash,
                         int windowMinutes) {
        Instant now = Instant.now();
        int window = windowMinutes <= 0 ? 10 : windowMinutes;
        jdbc.update("""
                        INSERT INTO loop_suppression (suppression_id, tenant_id, instance_id,
                            object_code, external_id, content_hash, source_event_id, created_at,
                            expires_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                Ids.newId("lp_"), tenantId, instanceId, objectCode, externalId, contentHash,
                sourceEventId, Timestamp.from(now),
                Timestamp.from(now.plus(Duration.ofMinutes(window))));
    }

    /**
     * 清除相关数据。
     */
    public void purgeExpired() {
        jdbc.update("DELETE FROM loop_suppression WHERE expires_at < ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(1))));
    }
}
