package com.fenglin.cloud.suite.bundle;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fenglin.cloud.common.api.SuiteFactoryErrors;

/**
 * 平台信任密钥（签名验签的 keyId → 公钥）。私钥保存在 KMS/HSM，本表只有公钥。
 */
@Repository
public class TrustedKeyRepository {

    private final JdbcTemplate jdbc;

    public TrustedKeyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 密钥记录，作为套件域内部传递的数据载体。
     */
    public record TrustedKey(String keyId, String algorithm, String publicKey, String publisherId,
                             String status, Instant revokedAt) {
        public boolean active() {
            return "ACTIVE".equals(status);
        }
    }

    /**
     * 查询相关数据，入参依次为密钥。
     *
     * @param keyId 密钥
     *
     * @return 相关数据
     */
    public Optional<TrustedKey> find(String keyId) {
        if (keyId == null || keyId.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("""
                        SELECT key_id, algorithm, public_key, publisher_id, status, revoked_at
                          FROM suite_trusted_key WHERE key_id = ?
                        """,
                (rs, i) -> new TrustedKey(rs.getString("key_id"), rs.getString("algorithm"),
                        rs.getString("public_key"), rs.getString("publisher_id"),
                        rs.getString("status"), toInstant(rs.getTimestamp("revoked_at"))),
                keyId).stream().findFirst();
    }

    public void register(String keyId, String algorithm, String publicKey, String publisherId,
                         String status) {
        try {
            jdbc.update("""
                            INSERT INTO suite_trusted_key (key_id, algorithm, public_key,
                                publisher_id, status, created_at)
                            VALUES (?, ?, ?, ?, ?, ?)
                            """,
                    keyId, algorithm, publicKey, publisherId, status,
                    Timestamp.from(Instant.now()));
        } catch (DuplicateKeyException ex) {
            jdbc.update("""
                    UPDATE suite_trusted_key SET algorithm = ?, public_key = ?,
                        publisher_id = ?, status = ?
                     WHERE key_id = ?
                    """, algorithm, publicKey, publisherId, status, keyId);
        }
    }

    /** 密钥轮换/吊销：吊销后历史签名按策略拒绝导入。 */
    public void revoke(String keyId) {
        jdbc.update("""
                UPDATE suite_trusted_key SET status = 'REVOKED', revoked_at = ? WHERE key_id = ?
                """, Timestamp.from(Instant.now()), keyId);
    }

    /**
     * 核验相关数据，入参依次为密钥、algorithm 入参。
     *
     * @param keyId 密钥
     *
     * @param algorithm algorithm 入参
     */
    public void verifyUsable(String keyId, String algorithm) {
        TrustedKey key = find(keyId)
                .orElseThrow(() -> SuiteFactoryErrors.signatureInvalid(
                        "签名密钥未登记：" + keyId));
        if (!key.active()) {
            throw SuiteFactoryErrors.signatureInvalid("签名密钥已吊销：" + keyId);
        }
        if (algorithm != null && !algorithm.equalsIgnoreCase(key.algorithm())) {
            throw SuiteFactoryErrors.signatureInvalid(
                    "签名算法与密钥登记不一致：" + algorithm + " / " + key.algorithm());
        }
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
