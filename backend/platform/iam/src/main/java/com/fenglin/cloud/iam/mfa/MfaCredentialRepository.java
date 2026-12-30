package com.fenglin.cloud.iam.mfa;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
/**
 * iam 持久化访问层（JdbcTemplate），租户隔离由数据库 RLS 策略强制。
 */
@Repository
public class MfaCredentialRepository {

    private final JdbcTemplate jdbc;

    public MfaCredentialRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Credential> find(String userId) {
        return jdbc.query("""
                        SELECT user_id, secret, status, recovery_codes, created_at, activated_at, last_used_at
                        FROM mfa_credential WHERE user_id = ?
                        """,
                (rs, i) -> new Credential(rs.getString("user_id"), rs.getString("secret"),
                        rs.getString("status"), rs.getString("recovery_codes"),
                        toInstant(rs.getTimestamp("created_at")),
                        toInstant(rs.getTimestamp("activated_at")),
                        toInstant(rs.getTimestamp("last_used_at"))),
                userId).stream().findFirst();
    }

    public void savePending(String userId, String secret, String recoveryCodes) {
        Instant now = Instant.now();
        int updated = jdbc.update("""
                UPDATE mfa_credential SET secret = ?, status = 'PENDING', recovery_codes = ?,
                    created_at = ?, activated_at = NULL, last_used_at = NULL
                WHERE user_id = ?
                """, secret, recoveryCodes, Timestamp.from(now), userId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO mfa_credential (user_id, secret, status, recovery_codes, created_at)
                    VALUES (?, ?, 'PENDING', ?, ?)
                    """, userId, secret, recoveryCodes, Timestamp.from(now));
        }
    }

    public void activate(String userId) {
        jdbc.update("""
                UPDATE mfa_credential SET status = 'ACTIVE', activated_at = ? WHERE user_id = ?
                """, Timestamp.from(Instant.now()), userId);
    }

    public void updateRecoveryCodes(String userId, String recoveryCodes) {
        jdbc.update("""
                UPDATE mfa_credential SET recovery_codes = ?, last_used_at = ? WHERE user_id = ?
                """, recoveryCodes, Timestamp.from(Instant.now()), userId);
    }

    public void touch(String userId) {
        jdbc.update("UPDATE mfa_credential SET last_used_at = ? WHERE user_id = ?",
                Timestamp.from(Instant.now()), userId);
    }

    public void delete(String userId) {
        jdbc.update("DELETE FROM mfa_credential WHERE user_id = ?", userId);
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record Credential(String userId, String secret, String status, String recoveryCodes,
                             Instant createdAt, Instant activatedAt, Instant lastUsedAt) {
    }
}
