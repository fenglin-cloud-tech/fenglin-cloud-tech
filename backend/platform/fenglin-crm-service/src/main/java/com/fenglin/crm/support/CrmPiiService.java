package com.fenglin.crm.support;

import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.PiiHasher;
import com.fenglin.crm.service.CrmTenantKeyService;
import org.springframework.stereotype.Component;

/**
 * CRM PII 处理：手机号 AES-256-GCM 加密存储 + 租户盐 SHA-256 检索哈希。
 *
 * <p>密文优先使用租户 DEK；解密时先尝试租户 DEK，失败后再用平台全局密钥读取历史密文。
 * 租户 DEK 不可用（缺少上下文/跨租户/解包失败）时直接报错，不会静默降级。</p>
 */
@Component
public class CrmPiiService {

    private final AesGcmCipher cipher;
    private final PiiHasher hasher;
    private final CrmTenantKeyService tenantKeyService;

    public CrmPiiService(AesGcmCipher cipher, PiiHasher hasher, CrmTenantKeyService tenantKeyService) {
        this.cipher = cipher;
        this.hasher = hasher;
        this.tenantKeyService = tenantKeyService;
    }

    public String tenantSalt(long tenantId) {
        return tenantKeyService.salt(tenantId);
    }

    public String mobileHash(long tenantId, String rawMobile) {
        String normalized = hasher.normalizePhone(rawMobile);
        return hasher.hashHex(normalized, tenantSalt(tenantId));
    }

    /** AAD 绑定租户与字段，防止密文跨租户/跨字段搬运。 */
    public String encryptMobile(long tenantId, String table, String rawMobile) {
        if (rawMobile == null || rawMobile.isBlank()) {
            return null;
        }
        String normalized = hasher.normalizePhone(rawMobile);
        return tenantKeyService.cipher(tenantId).encrypt(normalized, tenantId + ":" + table + ":mobile");
    }

    public String decryptMobile(long tenantId, String table, String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        String aad = tenantId + ":" + table + ":mobile";
        AesGcmCipher tenantCipher = tenantKeyService.cipher(tenantId);
        try {
            return tenantCipher.decrypt(encoded, aad);
        } catch (CryptoException tenantFailure) {
            try {
                return cipher.decrypt(encoded, aad);
            } catch (CryptoException globalFailure) {
                tenantFailure.addSuppressed(globalFailure);
                throw new CryptoException("租户 " + tenantId + " 的 " + table + ".mobile 解密失败："
                        + "租户 DEK 与历史平台密钥均无法解密", tenantFailure);
            }
        }
    }

    /** 仅保留尾号用于展示与客服核对。 */
    public String mobileTail(String rawMobile) {
        String normalized = hasher.normalizePhone(rawMobile);
        if (normalized == null || normalized.length() < 4) {
            return null;
        }
        return normalized.substring(normalized.length() - 4);
    }

    /** 列表/详情脱敏展示，禁止返回明文。 */
    public String maskByTail(String tail) {
        return tail == null || tail.isBlank() ? null : "***" + tail;
    }

    public boolean sameMobile(long tenantId, String rawMobile, String storedHash) {
        if (rawMobile == null || rawMobile.isBlank() || storedHash == null) {
            return false;
        }
        return storedHash.equals(mobileHash(tenantId, rawMobile));
    }
}
