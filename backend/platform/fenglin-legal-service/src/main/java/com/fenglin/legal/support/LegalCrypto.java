package com.fenglin.legal.support;

import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.PiiHasher;
import com.fenglin.legal.service.LegalTenantKeyService;
import org.springframework.stereotype.Component;

/**
 * 云法 PII 处理：签署人证件号/手机号、相对方联系人手机号 AES-256-GCM + 租户盐 SHA-256。
 *
 * <p>密文优先使用租户 DEK；解密时先尝试租户 DEK，失败后再用平台全局密钥读取历史密文。
 * 租户 DEK 不可用（缺少上下文/跨租户/解包失败）时直接报错，不会静默降级。</p>
 */
@Component
public class LegalCrypto {

    private final AesGcmCipher cipher;
    private final PiiHasher hasher;
    private final LegalTenantKeyService tenantKeyService;

    public LegalCrypto(AesGcmCipher cipher, PiiHasher hasher, LegalTenantKeyService tenantKeyService) {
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
        if (value == null || value.isBlank()) {
            return null;
        }
        return hasher.hashHex(value, tenantSalt(tenantId));
    }

    public String tail(String value) {
        if (value == null || value.length() < 4) {
            return null;
        }
        return value.substring(value.length() - 4);
    }

    public String mask(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return trimmed.substring(0, 2) + "****" + trimmed.substring(trimmed.length() - 2);
    }
}
