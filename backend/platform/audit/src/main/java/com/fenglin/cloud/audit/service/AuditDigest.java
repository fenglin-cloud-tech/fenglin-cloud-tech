package com.fenglin.cloud.audit.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import com.fenglin.cloud.common.crypto.SmCrypto;

/**
 * 审计摘要算法：默认 SHA-256，可按配置切换为 SM3（国密）。
 *
 * <p>算法随每条审计记录落库（audit_event.hash_algo），校验时按记录自身算法重算，
 * 因此 SHA-256 → SM3 的迁移不需要一次性改写历史数据。</p>
 */
final class AuditDigest {

    static final String SHA256 = "SHA-256";
    static final String SM3 = "SM3";

    private AuditDigest() {
    }

    static String digestHex(String algorithm, String value) {
        if (SM3.equalsIgnoreCase(algorithm)) {
            return SmCrypto.sm3Hex(value.getBytes(StandardCharsets.UTF_8));
        }
        try {
            byte[] digest = MessageDigest.getInstance(SHA256)
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 缺少 SHA-256", ex);
        }
    }

    static String normalize(String algorithm) {
        return SM3.equalsIgnoreCase(algorithm) ? SM3 : SHA256;
    }
}
