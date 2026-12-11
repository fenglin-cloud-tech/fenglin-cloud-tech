package com.fenglin.rnd.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.CryptoKeyMaterial;
import com.fenglin.common.crypto.FenglinCryptoProperties;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.crypto.TenantDekResolver;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.rnd.mapper.CommonsMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

/**
 * 云研租户密钥：按 tenant_id 维护 DEK 密文与哈希盐。
 *
 * <p>存量租户只有盐没有 DEK 时，首次访问原地生成 DEK 写回，不留下无 DEK 的活跃租户。
 * 租户上下文缺失、跨租户访问或 DEK 不可解包时直接抛 {@link CryptoException}，不回退平台全局密钥。</p>
 */
@Service
public class RndTenantKeyService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DEK_AAD_SUFFIX = ":devops_tenant_key:dek_cipher";
    private static final int KEY_VERSION = 1;

    private final CommonsMapper commonsMapper;
    private final AesGcmCipher cipher;
    private final CryptoKeyMaterial keyMaterial;
    private final TenantDekResolver dekResolver;

    public RndTenantKeyService(CommonsMapper commonsMapper, AesGcmCipher cipher,
                               CryptoKeyMaterial keyMaterial, FenglinCryptoProperties properties) {
        this.commonsMapper = commonsMapper;
        this.cipher = cipher;
        this.keyMaterial = keyMaterial;
        this.dekResolver = new TenantDekResolver(cipher, properties.getTenantDekCacheSeconds() * 1000L);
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
                "租户 " + tenantId + " 的 devops_tenant_key 缺少 dek_cipher，只读请求不会自动补齐，"
                        + "请先执行存量 DEK 迁移（PiiReencryptTool --to-tenant-dek --create-missing-tenant-dek）");
    }

    public void evict(long tenantId) {
        dekResolver.invalidate(tenantId);
    }

    private Map<String, Object> ensureKey(long tenantId) {
        assertTenantScope(tenantId);
        Map<String, Object> existing = commonsMapper.findActiveTenantKey(tenantId);
        if (existing != null && !isBlank(text(existing, "dekCipher"))) {
            return existing;
        }
        // 只读事务禁止补写 DEK：否则 PostgreSQL 拒绝写入并把事务标记为 rollback-only，
        // 最终由提交阶段抛出 UnexpectedRollbackException（历史 /api/rnd/v1/repos 500 的根因）。
        if (TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw missingDek(tenantId);
        }
        if (existing != null) {
            return backfillDek(tenantId, existing);
        }

        String salt = Base64.getEncoder().encodeToString(randomBytes());
        String dekCipher = cipher.encrypt(Base64.getEncoder().encodeToString(randomBytes()), dekAad(tenantId));
        String keyId = "dek-" + tenantId + "-v" + KEY_VERSION;
        commonsMapper.insertTenantKey(IdWorker.getId(), tenantId, KEY_VERSION, dekCipher, salt,
                keyId, keyMaterial.getKeyId(), userId());
        return requireRow(tenantId);
    }

    private Map<String, Object> backfillDek(long tenantId, Map<String, Object> existing) {
        int keyVersion = text(existing, "keyVersion") == null ? KEY_VERSION
                : Integer.parseInt(text(existing, "keyVersion"));
        String dekCipher = cipher.encrypt(Base64.getEncoder().encodeToString(randomBytes()), dekAad(tenantId));
        String keyId = text(existing, "keyId") == null
                ? "dek-" + tenantId + "-v" + keyVersion : text(existing, "keyId");
        commonsMapper.updateTenantDek(lng(existing, "id"), keyVersion, dekCipher, keyId,
                keyMaterial.getKeyId(), userId());
        return requireRow(tenantId);
    }

    private Map<String, Object> requireRow(long tenantId) {
        Map<String, Object> created = commonsMapper.findActiveTenantKey(tenantId);
        if (created == null || isBlank(text(created, "dekCipher"))) {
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

    private static long lng(Map<String, Object> row, String key) {
        return Long.parseLong(text(row, key));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String dekAad(long tenantId) {
        return tenantId + DEK_AAD_SUFFIX;
    }
}
