package com.fenglin.cloud.billing.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 计费写接口幂等：scope + idempotency_key 唯一，保存 request_hash 与响应快照。
 */
@Repository
public class IdempotencyRepository {

    private final JdbcTemplate jdbc;

    public IdempotencyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record Record(String requestHash, String responseJson) {
    }

    /**
     * 查询相关数据，入参依次为scope 入参、幂等键。
     *
     * @param scope scope 入参
     *
     * @param key 幂等键
     *
     * @return 相关数据
     */
    public Optional<Record> find(String scope, String key) {
        return jdbc.query("""
                        SELECT request_hash, response_json FROM billing_idempotency
                        WHERE scope = ? AND idempotency_key = ?
                        """, (rs, i) -> new Record(rs.getString("request_hash"),
                        rs.getString("response_json")), scope, key).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为scope 入参、幂等键、请求体、响应体JSON、now 入参。
     *
     * @param scope scope 入参
     *
     * @param key 幂等键
     *
     * @param requestHash 请求体
     *
     * @param responseJson 响应体JSON
     *
     * @param now now 入参
     */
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
