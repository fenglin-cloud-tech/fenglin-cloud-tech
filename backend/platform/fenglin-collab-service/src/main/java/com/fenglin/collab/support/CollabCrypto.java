package com.fenglin.collab.support;

import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.PiiHasher;
import com.fenglin.collab.service.CollabTenantKeyService;
import org.springframework.stereotype.Component;

/**
 * 云协敏感内容处理：正文 AES-256-GCM 密文 + 租户盐 SHA-256 哈希，与 CRM/PII 方案保持一致。
 *
 * <p>密文优先使用租户 DEK；解密时先尝试租户 DEK，失败后再用平台全局密钥读取历史密文。
 * 租户 DEK 不可用（缺少上下文/跨租户/解包失败）时直接报错，不会静默降级。</p>
 */
@Component
public class CollabCrypto {

    private final AesGcmCipher cipher;
    private final PiiHasher hasher;
    private final CollabTenantKeyService tenantKeyService;

    public CollabCrypto(AesGcmCipher cipher, PiiHasher hasher, CollabTenantKeyService tenantKeyService) {
        this.cipher = cipher;
        this.hasher = hasher;
        this.tenantKeyService = tenantKeyService;
    }

    public String tenantSalt(long tenantId) {
        return tenantKeyService.salt(tenantId);
    }

    /** AAD 绑定租户、表与字段，防止密文跨租户/跨字段搬运。 */
    public String encrypt(long tenantId, String table, String field, String plain) {
        if (plain == null || plain.isBlank()) {
            return null;
        }
        return tenantKeyService.cipher(tenantId).encrypt(plain, tenantId + ":" + table + ":" + field);
    }

    public String decrypt(long tenantId, String table, String field, String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        String aad = tenantId + ":" + table + ":" + field;
        AesGcmCipher tenantCipher = tenantKeyService.cipher(tenantId);
        try {
            return tenantCipher.decrypt(encoded, aad);
        } catch (CryptoException tenantFailure) {
            try {
                return cipher.decrypt(encoded, aad);
            } catch (CryptoException globalFailure) {
                tenantFailure.addSuppressed(globalFailure);
                throw new CryptoException("租户 " + tenantId + " 的 " + table + "." + field
                        + " 解密失败：租户 DEK 与历史平台密钥均无法解密", tenantFailure);
            }
        }
    }

    public String hash(long tenantId, String value) {
        if (value == null) {
            return null;
        }
        return hasher.hashHex(value, tenantSalt(tenantId));
    }

    /** 列表展示用脱敏摘要：文本截断，非文本按类型占位。 */
    public String summary(String msgType, String content) {
        if (content == null || content.isBlank()) {
            return switch (msgType == null ? "TEXT" : msgType) {
                case "IMAGE" -> "[图片]";
                case "FILE" -> "[文件]";
                case "AUDIO" -> "[语音]";
                case "VIDEO" -> "[视频]";
                case "CARD" -> "[卡片]";
                default -> null;
            };
        }
        String trimmed = content.strip();
        return trimmed.length() <= 60 ? trimmed : trimmed.substring(0, 60) + "…";
    }
}
