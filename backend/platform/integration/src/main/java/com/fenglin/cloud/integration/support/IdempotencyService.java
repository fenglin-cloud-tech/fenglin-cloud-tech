package com.fenglin.cloud.integration.support;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 管理端写操作幂等键（contracts/README §2.2）：同 tenant + scope + key 返回首次结果，
 * 同键不同请求体按 409 拒绝。写接口必须携带 {@code Idempotency-Key}（长度 8~80）。
 */
@Service
public class IdempotencyService {

    private static final Duration TTL = Duration.ofDays(7);
    private static final int MIN_KEY_LENGTH = 8;
    private static final int MAX_KEY_LENGTH = 80;

    private final JdbcTemplate jdbc;

    public IdempotencyService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 校验并返回幂等键；缺失或长度非法按契约拒绝。 */
    public String requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new ApiException("FL100400", "缺少必填请求头 Idempotency-Key",
                    HttpStatus.BAD_REQUEST);
        }
        String trimmed = key.trim();
        if (trimmed.length() < MIN_KEY_LENGTH || trimmed.length() > MAX_KEY_LENGTH) {
            throw new ApiException("FL100400",
                    "Idempotency-Key 长度需在 " + MIN_KEY_LENGTH + "~" + MAX_KEY_LENGTH + " 之间",
                    HttpStatus.BAD_REQUEST);
        }
        return trimmed;
    }

    /**
     * 查询可复用的首次结果。
     *
     * @throws ApiException 同键不同请求体（FL100409）
     */
    public Optional<String> replay(String scope, String key, String requestBody) {
        String tenantId = TenantContext.requireTenantId();
        String hash = Hashing.sha256(requestBody == null ? "" : requestBody);
        return jdbc.query("""
                        SELECT request_hash, resource_id, status FROM idempotency_record
                         WHERE tenant_id = ? AND scope = ? AND idempotency_key = ?
                        """,
                (rs, i) -> new String[]{rs.getString("request_hash"),
                        rs.getString("resource_id"), rs.getString("status")},
                tenantId, scope, key).stream().findFirst().map(row -> {
            if (!hash.equals(row[0])) {
                throw new ApiException("FL100409",
                        "相同 Idempotency-Key 的请求体与首次不一致，已拒绝", HttpStatus.CONFLICT);
            }
            return row[1];
        });
    }

    /** 记录首次结果（覆盖同键记录，幂等）。 */
    public void remember(String scope, String key, String requestBody, String resourceId) {
        String tenantId = TenantContext.requireTenantId();
        Instant now = Instant.now();
        jdbc.update("DELETE FROM idempotency_record WHERE tenant_id = ? AND scope = ?"
                + " AND idempotency_key = ?", tenantId, scope, key);
        jdbc.update("""
                        INSERT INTO idempotency_record (tenant_id, scope, idempotency_key,
                            request_hash, resource_id, status, created_at, expires_at)
                        VALUES (?, ?, ?, ?, ?, 'DONE', ?, ?)
                        """,
                tenantId, scope, key,
                Hashing.sha256(requestBody == null ? "" : requestBody),
                resourceId, Timestamp.from(now), Timestamp.from(now.plus(TTL)));
    }
}
