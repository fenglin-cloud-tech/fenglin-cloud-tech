package com.fenglin.iam.support;

import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.PiiHasher;
import com.fenglin.iam.service.IamTenantKeyService;
import org.springframework.stereotype.Component;

/**
 * IAM PII 处理：手机号/邮箱 AES-256-GCM 密文 + 租户盐 SHA-256 哈希。
 *
 * <p>密文优先使用租户 DEK；解密时先尝试租户 DEK，失败后再用平台全局密钥读取历史密文。
 * 租户 DEK 不可用（缺少上下文/跨租户/解包失败）时直接报错，不会静默降级。</p>
 */
@Component
public class IamCrypto {

    private static final String MOBILE_AAD_SUFFIX = ":hub_user:mobile_enc";
    private static final String EMAIL_AAD_SUFFIX = ":hub_user:email_enc";

    private final AesGcmCipher cipher;
    private final PiiHasher hasher;
    private final IamTenantKeyService tenantKeyService;

    public IamCrypto(AesGcmCipher cipher, PiiHasher hasher, IamTenantKeyService tenantKeyService) {
        this.cipher = cipher;
        this.hasher = hasher;
        this.tenantKeyService = tenantKeyService;
    }

    public String normalizePhone(String phone) {
        return hasher.normalizePhone(phone);
    }

    public String normalizeEmail(String email) {
        return hasher.normalizeEmail(email);
    }

    /** AAD 绑定租户、表与字段，防止密文跨租户/跨字段搬运。 */
    public String encryptMobile(long tenantId, String plain) {
        if (plain == null || plain.isBlank()) {
            return null;
        }
        return tenantKeyService.cipher(tenantId).encrypt(plain, tenantId + MOBILE_AAD_SUFFIX);
    }

    public String hashMobile(long tenantId, String normalized) {
        if (normalized == null || normalized.isBlank()) {
            return null;
        }
        return hasher.hashHex(normalized, tenantKeyService.salt(tenantId));
    }

    public String encryptEmail(long tenantId, String plain) {
        if (plain == null || plain.isBlank()) {
            return null;
        }
        return tenantKeyService.cipher(tenantId).encrypt(plain, tenantId + EMAIL_AAD_SUFFIX);
    }

    public String hashEmail(long tenantId, String normalized) {
        if (normalized == null || normalized.isBlank()) {
            return null;
        }
        return hasher.hashHex(normalized, tenantKeyService.salt(tenantId));
    }

    public String decryptMobile(long tenantId, String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        String aad = tenantId + MOBILE_AAD_SUFFIX;
        AesGcmCipher tenantCipher = tenantKeyService.cipher(tenantId);
        try {
            return tenantCipher.decrypt(encoded, aad);
        } catch (CryptoException tenantFailure) {
            try {
                return cipher.decrypt(encoded, aad);
            } catch (CryptoException globalFailure) {
                tenantFailure.addSuppressed(globalFailure);
                throw new CryptoException("租户 " + tenantId + " 的手机号解密失败："
                        + "租户 DEK 与历史平台密钥均无法解密", tenantFailure);
            }
        }
    }

    /** 手机号脱敏：保留前 3 位与后 4 位，例如 +86138****1234。 */
    public String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String trimmed = phone.strip();
        if (trimmed.length() <= 7) {
            return "***";
        }
        return trimmed.substring(0, 3) + "****" + trimmed.substring(trimmed.length() - 4);
    }
}
