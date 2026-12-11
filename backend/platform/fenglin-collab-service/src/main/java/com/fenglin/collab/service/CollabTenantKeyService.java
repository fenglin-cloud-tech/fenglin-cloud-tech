package com.fenglin.collab.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.CryptoKeyMaterial;
import com.fenglin.common.crypto.FenglinCryptoProperties;
import com.fenglin.common.crypto.TenantDekResolver;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.collab.mapper.CollabTenantKeyMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

/**
 * 云协租户密钥：按 tenant_id 维护 DEK 密文与哈希盐。
 *
 * <p>哈希盐继续由服务密钥与租户 ID 确定性派生并落库，保证历史哈希可比；
 * 加密数据密钥首次使用时生成并用平台 KEK 包装写回。租户上下文缺失、跨租户访问或
 * DEK 不可解包时直接抛 {@link CryptoException}，不回退平台全局密钥。</p>
 */
@Service
public class CollabTenantKeyService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DEK_AAD_SUFFIX = ":collab_tenant_key:dek_cipher";
    private static final int KEY_VERSION = 1;

    private final CollabTenantKeyMapper tenantKeyMapper;
    private final AesGcmCipher cipher;
    private final CryptoKeyMaterial keyMaterial;
    private final TenantDekResolver dekResolver;
    private final String saltSecret;

    public CollabTenantKeyService(CollabTenantKeyMapper tenantKeyMapper, AesGcmCipher cipher,
                                  CryptoKeyMaterial keyMaterial, FenglinCryptoProperties properties,
                                  @Value("${fenglin.collab.pii-salt-secret}") String saltSecret) {
        this.tenantKeyMapper = tenantKeyMapper;
        this.cipher = cipher;
        this.keyMaterial = keyMaterial;
        this.dekResolver = new TenantDekResolver(cipher, properties.getTenantDekCacheSeconds() * 1000L);
        this.saltSecret = saltSecret;
    }

    @Transactional
    public String salt(long tenantId) {
        return text(ensureKey(tenantId), "tenantSalt");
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
                "租户 " + tenantId + " 的 collab_tenant_key 缺少 dek_cipher，只读请求不会自动补齐，"
                        + "请先执行存量 DEK 迁移");
    }

    public void evict(long tenantId) {
        dekResolver.invalidate(tenantId);
    }

    private Map<String, Object> ensureKey(long tenantId) {
        assertTenantScope(tenantId);
        Map<String, Object> existing = tenantKeyMapper.findActive(tenantId);
        if (existing != null) {
            if (isBlank(text(existing, "dekCipher"))) {
                throw missingDek(tenantId);
            }
            return existing;
        }
        if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw missingDek(tenantId);
        }

        String dekCipher = cipher.encrypt(Base64.getEncoder().encodeToString(randomBytes()), dekAad(tenantId));
        String keyId = "dek-" + tenantId + "-v" + KEY_VERSION;
        tenantKeyMapper.insertKey(IdWorker.getId(), tenantId, KEY_VERSION, dekCipher,
                deriveSalt(tenantId), keyId, keyMaterial.getKeyId(), userId());

        Map<String, Object> created = tenantKeyMapper.findActive(tenantId);
        if (created == null) {
            throw new CryptoException("租户 " + tenantId + " 的密钥写入后无法读取，请检查 RLS 与租户上下文");
        }
        return created;
    }

    /** 与历史实现一致：SHA-256(服务密钥 | tenantId)，保证已存哈希仍可检索。 */
    private String deriveSalt(long tenantId) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(saltSecret.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '|');
            digest.update(Long.toString(tenantId).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", ex);
        }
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

    private byte[] randomBytes() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private long userId() {
        TenantContext.Snapshot snapshot = TenantContext.get();
        return snapshot == null || snapshot.userId() == null ? 0L : snapshot.userId();
    }

    private static String text(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : value.toString();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String dekAad(long tenantId) {
        return tenantId + DEK_AAD_SUFFIX;
    }
}
