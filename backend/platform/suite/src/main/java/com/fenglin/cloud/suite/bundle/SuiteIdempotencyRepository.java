package com.fenglin.cloud.suite.bundle;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.common.api.SuiteFactoryErrors;

/**
 * 管理端写接口幂等（契约 §2.2）：同 tenant + scope + key 返回首次结果；
 * 同 key 不同请求哈希按 FL130103 拒绝。
 */
@Repository
public class SuiteIdempotencyRepository {

    private final JdbcTemplate jdbc;

    public SuiteIdempotencyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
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
                          FROM suite_idempotency_record
                         WHERE tenant_id = ? AND scope = ? AND idempotency_key = ?
                        """,
                (rs, i) -> new Record(rs.getString("tenant_id"), rs.getString("scope"),
                        rs.getString("idempotency_key"), rs.getString("request_hash"),
                        rs.getString("resource_id"), rs.getString("status")),
                nullToEmpty(tenantId), scope, key).stream().findFirst();
    }

    /**
     * 先查再占：已存在则比对请求哈希；一致返回既有记录（调用方返回首次结果），
     * 不一致抛 FL130103。返回空表示本次抢占成功。
     */
    public Optional<Record> begin(String tenantId, String scope, String key, String requestHash) {
        String tenant = nullToEmpty(tenantId);
        Instant now = Instant.now();
        jdbc.update("""
                DELETE FROM suite_idempotency_record
                 WHERE tenant_id = ? AND scope = ? AND idempotency_key = ? AND expires_at < ?
                """, tenant, scope, key, Timestamp.from(now));
        Optional<Record> existing = find(tenant, scope, key);
        if (existing.isPresent()) {
            if (!existing.get().requestHash().equals(requestHash)) {
                throw SuiteFactoryErrors.conflict("相同 Idempotency-Key 的请求内容不一致");
            }
            return existing;
        }
        try {
            jdbc.update("""
                            INSERT INTO suite_idempotency_record (tenant_id, scope, idempotency_key,
                                request_hash, status, created_at, expires_at)
                            VALUES (?, ?, ?, ?, 'IN_PROGRESS', ?, ?)
                            """, tenant, scope, key, requestHash, Timestamp.from(now),
                    Timestamp.from(now.plus(Duration.ofDays(7))));
            return Optional.empty();
        } catch (DuplicateKeyException ex) {
            return find(tenant, scope, key);
        }
    }

    public void complete(String tenantId, String scope, String key, String resourceId,
                         String status) {
        jdbc.update("""
                UPDATE suite_idempotency_record SET resource_id = ?, status = ?
                 WHERE tenant_id = ? AND scope = ? AND idempotency_key = ?
                """, resourceId, status, nullToEmpty(tenantId), scope, key);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
