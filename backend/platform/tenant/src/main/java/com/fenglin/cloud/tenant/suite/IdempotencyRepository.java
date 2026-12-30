package com.fenglin.cloud.tenant.suite;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 管理端写操作幂等键：同一 key + 同一请求哈希返回首次结果；
 * 同 key 不同请求哈希按 FL110206 拒绝（设计 01 §4.3）。
 */
@Repository
public class IdempotencyRepository {

    private final JdbcTemplate jdbc;

    public IdempotencyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Record(String tenantId, String scope, String idempotencyKey, String requestHash,
                         String resourceId, String status) {
    }

    /**
     * 查询相关数据，入参依次为租户标识、scope 入参、幂等键。
     *
     * @param tenantId 租户标识
     *
     * @param scope scope 入参
     *
     * @param key 幂等键
     *
     * @return 相关数据
     */
    public Optional<Record> find(String tenantId, String scope, String key) {
        return jdbc.query("""
                        SELECT tenant_id, scope, idempotency_key, request_hash, resource_id, status
                          FROM idempotency_record
                         WHERE tenant_id = ? AND scope = ? AND idempotency_key = ?
                        """,
                (rs, i) -> new Record(rs.getString("tenant_id"), rs.getString("scope"),
                        rs.getString("idempotency_key"), rs.getString("request_hash"),
                        rs.getString("resource_id"), rs.getString("status")),
                tenantId, scope, key).stream().findFirst();
    }

    /**
     * 抢占幂等键。返回 null 表示已存在同键记录（调用方比对 request_hash）；
     * 返回记录表示本次新建成功。
     */
    public Record begin(String tenantId, String scope, String key, String requestHash) {
        Instant now = Instant.now();
        jdbc.update("DELETE FROM idempotency_record WHERE tenant_id = ? AND scope = ?"
                + " AND idempotency_key = ? AND expires_at < ?",
                tenantId, scope, key, Timestamp.from(now));
        try {
            jdbc.update("""
                            INSERT INTO idempotency_record (tenant_id, scope, idempotency_key,
                                request_hash, status, created_at, expires_at)
                            VALUES (?, ?, ?, ?, 'IN_PROGRESS', ?, ?)
                            """,
                    tenantId, scope, key, requestHash, Timestamp.from(now),
                    Timestamp.from(now.plus(Duration.ofDays(7))));
            return new Record(tenantId, scope, key, requestHash, null, "IN_PROGRESS");
        } catch (DuplicateKeyException ex) {
            return null;
        }
    }

    public void complete(String tenantId, String scope, String key, String resourceId,
                         String status) {
        jdbc.update("""
                        UPDATE idempotency_record
                           SET resource_id = ?, status = ?
                         WHERE tenant_id = ? AND scope = ? AND idempotency_key = ?
                        """, resourceId, status, tenantId, scope, key);
    }
}
