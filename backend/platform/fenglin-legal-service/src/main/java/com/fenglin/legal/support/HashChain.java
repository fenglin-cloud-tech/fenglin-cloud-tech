package com.fenglin.legal.support;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 哈希链：prev_hash + 业务字段 -> block_hash，SHA-256，用于用印/签署/存证/DLP 审计防篡改。
 */
@Component
public class HashChain {

    public String sha256(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                if (part != null) {
                    digest.update(part.getBytes(StandardCharsets.UTF_8));
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    /** HMAC-SHA256：用于 CA/服务间回调验签，密钥由部署配置注入。 */
    public String hmacSha256(String secret, String content) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("回调验签密钥未配置");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 不可用", ex);
        }
    }

    public String block(String tenantId, String table, String bizId, String content, String prevHash) {
        return sha256(tenantId, "|", table, "|", bizId, "|", content == null ? "" : content,
                "|", prevHash == null ? "" : prevHash);
    }
}
