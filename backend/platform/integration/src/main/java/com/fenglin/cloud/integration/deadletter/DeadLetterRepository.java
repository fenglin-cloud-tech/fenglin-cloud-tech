package com.fenglin.cloud.integration.deadletter;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.integration.support.Ids;

/**
 * 统一死信存储（Webhook / Sync / Event 共用视图，设计 02 §8.2）。
 */
@Repository
public class DeadLetterRepository {

    private final JdbcTemplate jdbc;

    public DeadLetterRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 死信信件记录，作为集成平台域内部传递的数据载体。
     */
    public record DeadLetterRow(String deadLetterId, String tenantId, String instanceId,
                                String source, String refId, String errorCode,
                                String errorMessage, String payloadJson, String payloadHash,
                                int attempts, String status, Instant expireAt,
                                Instant createdAt, Instant replayedAt) {
    }

    /** 同一租户 + 来源 + payloadHash 的 OPEN 死信只保留一条，避免重复同步刷爆死信。 */
    public Optional<String> findOpenByHash(String tenantId, String source, String payloadHash) {
        return jdbc.query("""
                        SELECT dead_letter_id FROM dead_letter
                         WHERE tenant_id = ? AND source = ? AND payload_hash = ? AND status = 'OPEN'
                         ORDER BY created_at DESC LIMIT 1
                        """, (rs, i) -> rs.getString("dead_letter_id"),
                tenantId, source, payloadHash).stream().findFirst();
    }

    /**
     * 判断相关数据，入参依次为租户标识、payloadHash 入参、exceptId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param payloadHash payloadHash 入参
     *
     * @param exceptId exceptId 入参
     *
     * @return 相关数据
     */
    public boolean hasReplayedHash(String tenantId, String payloadHash, String exceptId) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM dead_letter
                         WHERE tenant_id = ? AND payload_hash = ? AND status = 'REPLAYED'
                           AND dead_letter_id <> ?
                        """, Long.class, tenantId, payloadHash, exceptId);
        return count != null && count > 0;
    }

    public DeadLetterRow insert(String tenantId, String instanceId, String source, String refId,
                                String errorCode, String errorMessage, String payloadJson,
                                String payloadHash, int attempts) {
        String id = Ids.newId("dl_");
        Instant now = Instant.now();
        Instant expireAt = now.plus(Duration.ofDays(90));
        String message = errorMessage == null ? null
                : errorMessage.substring(0, Math.min(1000, errorMessage.length()));
        jdbc.update("""
                        INSERT INTO dead_letter (dead_letter_id, tenant_id, instance_id, source,
                            ref_id, error_code, error_message, payload_json, payload_hash,
                            attempts, status, expire_at, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?)
                        """,
                id, tenantId, instanceId, source, refId, errorCode, message, payloadJson,
                payloadHash, attempts, Timestamp.from(expireAt), Timestamp.from(now));
        return new DeadLetterRow(id, tenantId, instanceId, source, refId, errorCode, message,
                payloadJson, payloadHash, attempts, "OPEN", expireAt, now, null);
    }

    /**
     * 查询相关数据，入参依次为租户标识、死信信件。
     *
     * @param tenantId 租户标识
     *
     * @param deadLetterId 死信信件
     *
     * @return 相关数据
     */
    public Optional<DeadLetterRow> find(String tenantId, String deadLetterId) {
        return jdbc.query("""
                        SELECT dead_letter_id, tenant_id, instance_id, source, ref_id, error_code, error_message,
                               payload_json, payload_hash, attempts, status, expire_at, created_at,
                               replayed_at FROM dead_letter WHERE tenant_id = ? AND dead_letter_id = ?
                        """, this::map, tenantId, deadLetterId).stream().findFirst();
    }

    public List<DeadLetterRow> list(String tenantId, String source, String status, int offset,
                                    int limit) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        StringBuilder where = new StringBuilder();
        if (source != null && !source.isBlank()) {
            where.append(" AND source = ?");
            args.add(source.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        args.add(limit);
        args.add(offset);
        return jdbc.query("SELECT dead_letter_id, tenant_id, instance_id, source, ref_id, error_code, error_message, "
                + "payload_json, payload_hash, attempts, status, expire_at, created_at, "
                + "replayed_at FROM dead_letter WHERE tenant_id = ? " + where
                + " ORDER BY created_at DESC LIMIT ? OFFSET ?", this::map, args.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、来源、状态。
     *
     * @param tenantId 租户标识
     *
     * @param source 来源
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public long count(String tenantId, String source, String status) {
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        StringBuilder where = new StringBuilder();
        if (source != null && !source.isBlank()) {
            where.append(" AND source = ?");
            args.add(source.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM dead_letter WHERE tenant_id = ? "
                + where, Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    /**
     * 统计开放，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 开放
     */
    public long countOpen(String tenantId) {
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM dead_letter WHERE tenant_id = ? AND status = 'OPEN'
                """, Long.class, tenantId);
        return total == null ? 0 : total;
    }

    /**
     * 处理相关数据，入参依次为租户标识、死信信件、replayedAt 入参。
     *
     * @param tenantId 租户标识
     *
     * @param deadLetterId 死信信件
     *
     * @param replayedAt replayedAt 入参
     */
    public void markReplayed(String tenantId, String deadLetterId, Instant replayedAt) {
        jdbc.update("""
                        UPDATE dead_letter SET status = 'REPLAYED', replayed_at = ?
                         WHERE tenant_id = ? AND dead_letter_id = ?
                        """, Timestamp.from(replayedAt), tenantId, deadLetterId);
    }

    /**
     * 处理相关数据，入参依次为租户标识、死信信件。
     *
     * @param tenantId 租户标识
     *
     * @param deadLetterId 死信信件
     */
    public void markDiscarded(String tenantId, String deadLetterId) {
        jdbc.update("""
                        UPDATE dead_letter SET status = 'DISCARDED'
                         WHERE tenant_id = ? AND dead_letter_id = ?
                        """, tenantId, deadLetterId);
    }

    private DeadLetterRow map(ResultSet rs, int rowNum) throws SQLException {
        return new DeadLetterRow(rs.getString("dead_letter_id"), rs.getString("tenant_id"),
                rs.getString("instance_id"), rs.getString("source"), rs.getString("ref_id"),
                rs.getString("error_code"), rs.getString("error_message"),
                rs.getString("payload_json"), rs.getString("payload_hash"),
                rs.getInt("attempts"), rs.getString("status"),
                toInstant(rs.getTimestamp("expire_at")), toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("replayed_at")));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
