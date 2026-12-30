package com.fenglin.cloud.audit.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * 审计哈希链计算：{@code record_hash = SHA-256(prev_hash || 规范化字段)}。
 *
 * <p>规范化采用“长度前缀 + 字段值”，避免字段内容含分隔符导致不同事件产生相同摘要。
 * 字段范围与 audit_event 列一致，另含 chain_seq 与 occurred_at，任何改动都会破坏链。</p>
 */
public final class AuditHashChain {

    public static final String GENESIS_HASH = "0".repeat(64);
    static final String PLATFORM_SCOPE = "__platform__";

    private AuditHashChain() {
    }

    static String compute(String prevHash, long seq, String id, String tenantId, String actorId,
                          String actorName, String clientId, String action, String objectType,
                          String objectId, String result, String detail, String requestId,
                          String ip, Instant occurredAt) {
        return compute(prevHash, seq, id, tenantId, actorId, actorName, clientId, action,
                objectType, objectId, result, detail, requestId, ip, occurredAt, AuditDigest.SHA256);
    }

    static String compute(String prevHash, long seq, String id, String tenantId, String actorId,
                          String actorName, String clientId, String action, String objectType,
                          String objectId, String result, String detail, String requestId,
                          String ip, Instant occurredAt, String algorithm) {
        StringBuilder canonical = new StringBuilder(256);
        append(canonical, prevHash);
        append(canonical, Long.toString(seq));
        append(canonical, id);
        append(canonical, tenantId);
        append(canonical, actorId);
        append(canonical, actorName);
        append(canonical, clientId);
        append(canonical, action);
        append(canonical, objectType);
        append(canonical, objectId);
        append(canonical, result);
        append(canonical, detail);
        append(canonical, requestId);
        append(canonical, ip);
        append(canonical, occurredAt == null ? null : occurredAt.toString());
        return AuditDigest.digestHex(algorithm, canonical.toString());
    }

    public static String scopeOf(String tenantId) {
        return tenantId == null || tenantId.isBlank() ? PLATFORM_SCOPE : tenantId;
    }

    private static void append(StringBuilder builder, String value) {
        if (value == null) {
            builder.append("-1:");
            return;
        }
        builder.append(value.length()).append(':').append(value).append('\u001f');
    }

    static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 缺少 SHA-256", ex);
        }
    }
}
