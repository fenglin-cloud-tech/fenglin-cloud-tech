package com.fenglin.iam.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.CryptoKeyMaterial;
import com.fenglin.common.crypto.FenglinCryptoProperties;
import com.fenglin.common.crypto.TenantDekResolver;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.iam.mapper.IamTenantKeyMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

/**
 * 租户密钥：按 tenant_id 维护 DEK 密文与哈希盐。
 *
 * <p>DEK 首次使用时生成，用平台 KEK（AES-GCM，AAD 绑定租户与字段）包装后存入 dek_cipher；
 * 读取时解包并缓存。租户上下文缺失、跨租户访问或 DEK 不可解包时直接抛出
 * {@link CryptoException}，不回退到平台全局密钥。</p>
 */
@Service
public class IamTenantKeyService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DEK_AAD_SUFFIX = ":hub_tenant_key:dek_cipher";
    private static final int KEY_VERSION = 1;

    private final IamTenantKeyMapper tenantKeyMapper;
    private final AesGcmCipher cipher;
    private final CryptoKeyMaterial keyMaterial;
    private final TenantDekResolver dekResolver;

    public IamTenantKeyService(IamTenantKeyMapper tenantKeyMapper, AesGcmCipher cipher,
                               CryptoKeyMaterial keyMaterial, FenglinCryptoProperties properties) {
        this.tenantKeyMapper = tenantKeyMapper;
        this.cipher = cipher;
        this.keyMaterial = keyMaterial;
        this.dekResolver = new TenantDekResolver(cipher, properties.getTenantDekCacheSeconds() * 1000L);
    }

    @Transactional
    public String salt(long tenantId) {
        Map<String, Object> row = ensureKey(tenantId);
        return (String) row.get("tenantSalt");
    }

    /** 返回该租户 DEK 对应的密文器；租户密钥不可用时抛异常，禁止降级到平台密钥。 */
    @Transactional
    public AesGcmCipher cipher(long tenantId) {
        Map<String, Object> row = ensureKey(tenantId);
        String dekCipher = text(row, "dekCipher");
        if (dekCipher == null || dekCipher.isBlank()) {
            throw missingDek(tenantId);
        }
        return dekResolver.resolve(tenantId, dekCipher, text(row, "keyId"), dekAad(tenantId));
    }

    private static BizException missingDek(long tenantId) {
        return new BizException(CommonErrorCode.TENANT_DEK_MISSING,
                "租户 " + tenantId + " 的 hub_tenant_key 缺少 dek_cipher，只读请求不会自动补齐，"
                        + "请先执行存量 DEK 迁移");
    }

    /** 租户 DEK 轮换后主动失效本地缓存。 */
    public void evict(long tenantId) {
        dekResolver.invalidate(tenantId);
    }

    private Map<String, Object> ensureKey(long tenantId) {
        assertTenantScope(tenantId);
        Map<String, Object> existing = tenantKeyMapper.findActive(tenantId);
        if (existing != null) {
            if (text(existing, "dekCipher") == null) {
                throw missingDek(tenantId);
            }
            return existing;
        }
        if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw missingDek(tenantId);
        }

        byte[] saltBytes = new byte[32];
        byte[] dekBytes = new byte[32];
        RANDOM.nextBytes(saltBytes);
        RANDOM.nextBytes(dekBytes);
        String salt = Base64.getEncoder().encodeToString(saltBytes);
        String dekCipher = cipher.encrypt(Base64.getEncoder().encodeToString(dekBytes), dekAad(tenantId));
        String keyId = "dek-" + tenantId + "-v" + KEY_VERSION;
        TenantContext.Snapshot snapshot = TenantContext.get();
        Long userId = snapshot == null ? null : snapshot.userId();
        tenantKeyMapper.insertKey(IdWorker.getId(), tenantId, KEY_VERSION, dekCipher, salt,
                keyId, keyMaterial.getKeyId(), userId == null ? 0L : userId);

        Map<String, Object> created = tenantKeyMapper.findActive(tenantId);
        if (created == null) {
            throw new CryptoException("租户 " + tenantId + " 的密钥写入后无法读取，请检查 RLS 与租户上下文");
        }
        return created;
    }

    private void assertTenantScope(long tenantId) {
        if (tenantId <= 0) {
            throw new CryptoException("租户 DEK 仅适用于正数租户，平台级数据不得使用租户密钥");
        }
        TenantContext.Snapshot snapshot = TenantContext.get();
        if (snapshot == null || snapshot.tenantId() == null) {
            throw new CryptoException("缺少租户上下文，拒绝读取/创建租户 " + tenantId + " 的 DEK");
        }
        if (snapshot.tenantId() != tenantId) {
            throw new CryptoException("跨租户访问租户 DEK 被拒绝：上下文租户=" + snapshot.tenantId()
                    + "，目标租户=" + tenantId);
        }
    }

    private static String text(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : value.toString();
    }

    private static String dekAad(long tenantId) {
        return tenantId + DEK_AAD_SUFFIX;
    }
}
