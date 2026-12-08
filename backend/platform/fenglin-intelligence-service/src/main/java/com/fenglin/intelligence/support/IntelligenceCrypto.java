package com.fenglin.intelligence.support;

import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.PiiHasher;
import com.fenglin.intelligence.service.IntelligenceTenantKeyService;
import org.springframework.stereotype.Component;

/**
 * 云智 PII/凭据加解密与指纹：AES-256-GCM 密文 + 租户盐 SHA-256 哈希。
 *
 * <p>密文优先使用租户 DEK；解密时先尝试租户 DEK，失败后再用平台全局密钥读取历史密文。
 * 租户 DEK 不可用（缺少上下文/跨租户/解包失败）时直接报错，不会静默降级。</p>
 */
@Component
public class IntelligenceCrypto {

    private final AesGcmCipher cipher;
    private final PiiHasher hasher;
    private final IntelligenceTenantKeyService tenantKeyService;

    public IntelligenceCrypto(AesGcmCipher cipher, PiiHasher hasher,
                              IntelligenceTenantKeyService tenantKeyService) {
        this.cipher = cipher;
        this.hasher = hasher;
        this.tenantKeyService = tenantKeyService;
    }

    public String encrypt(String plaintext, String aad) {
        if (plaintext == null) {
            return null;
        }
        return tenantKeyService.cipher(IntelligenceContext.tenantId()).encrypt(plaintext, aad);
    }

    public String decrypt(String ciphertext, String aad) {
        if (ciphertext == null) {
            return null;
        }
        AesGcmCipher tenantCipher = tenantKeyService.cipher(IntelligenceContext.tenantId());
        try {
            return tenantCipher.decrypt(ciphertext, aad);
        } catch (CryptoException tenantFailure) {
            try {
                return cipher.decrypt(ciphertext, aad);
            } catch (CryptoException globalFailure) {
                tenantFailure.addSuppressed(globalFailure);
                throw new CryptoException("租户 " + IntelligenceContext.tenantId()
                        + " 的密文解密失败：租户 DEK 与历史平台密钥均无法解密", tenantFailure);
            }
        }
    }

    public String hash(String value) {
        return hasher.hashHex(value, tenantSalt());
    }

    public String mask(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.length() <= 4) {
            return "****";
        }
        return value.substring(0, 2) + "****" + value.substring(value.length() - 2);
    }

    private String tenantSalt() {
        return tenantKeyService.salt(IntelligenceContext.tenantId());
    }
}
