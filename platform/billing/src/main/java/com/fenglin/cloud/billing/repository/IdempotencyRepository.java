package com.fenglin.cloud.billing.repository;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

/**
 * 计费写接口幂等：scope + idempotency_key 唯一，保存 request_hash 与响应快照。
 */
@Repository
public class IdempotencyRepository {

    private final JdbcTemplate jdbc;

    public IdempotencyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Record(String requestHash, String responseJson) {
    }

    public Optional<Record> find(String scope, String key) {
        return jdbc.query("""
                        SELECT request_hash, response_json FROM billing_idempotency
                        WHERE scope = ? AND idempotency_key = ?
                        """, (rs, i) -> new Record(rs.getString("request_hash"),
                        rs.getString("response_json")), scope, key).stream().findFirst();
    }

    public void insert(String scope, String key, String requestHash, String responseJson, Instant now) {
        try {
            jdbc.update("""
                    INSERT INTO billing_idempotency (scope, idempotency_key, request_hash,
                        response_json, created_at)
                    VALUES (?, ?, ?, ?, ?)
                    """, scope, key, requestHash, responseJson, Timestamp.from(now));
        } catch (DuplicateKeyException ignored) {
            // 并发同键：以先写入者为准，调用方读取后回放
        }
    }
}
