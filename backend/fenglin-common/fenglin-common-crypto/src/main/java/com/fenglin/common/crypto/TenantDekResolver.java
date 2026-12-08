package com.fenglin.common.crypto;

import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户 DEK 解析与缓存。
 *
 * <p>dek_cipher 由平台 KEK（{@link AesGcmCipher}，支持 current/previous 双读）解包，
 * 解包失败、租户 ID 非法或 DEK 缺失时抛出 {@link CryptoException}，禁止静默回退到平台全局密钥。
 * 缓存以 tenantId 为键，命中时校验 dek_cipher 未变化，并按 TTL 过期以支持密钥轮换。</p>
 */
public final class TenantDekResolver {

    private static final int DEK_LENGTH_BYTES = 32;
    private static final long DEFAULT_TTL_MILLIS = 300_000L;

    private final AesGcmCipher kekCipher;
    private final long ttlMillis;
    private final ConcurrentHashMap<Long, CachedDek> cache = new ConcurrentHashMap<>();

    public TenantDekResolver(AesGcmCipher kekCipher) {
        this(kekCipher, DEFAULT_TTL_MILLIS);
    }

    public TenantDekResolver(AesGcmCipher kekCipher, long ttlMillis) {
        if (kekCipher == null) {
            throw new IllegalArgumentException("KEK 不能为空");
        }
        this.kekCipher = kekCipher;
        this.ttlMillis = ttlMillis <= 0 ? DEFAULT_TTL_MILLIS : ttlMillis;
    }

    /**
     * 解包租户 DEK 并返回对应密文器。调用方必须保证 dek_cipher 来自该租户的 ACTIVE 记录。
     */
    public AesGcmCipher resolve(long tenantId, String wrappedDek, String dekKeyId, String aad) {
        if (tenantId <= 0) {
            throw new CryptoException("租户 DEK 仅适用于正数租户，当前 tenantId=" + tenantId);
        }
        if (wrappedDek == null || wrappedDek.isBlank()) {
            throw new CryptoException("租户 " + tenantId + " 缺少 dek_cipher，拒绝回退到平台全局密钥");
        }
        long now = System.nanoTime();
        CachedDek cached = cache.get(tenantId);
        if (cached != null && cached.wrappedDek().equals(wrappedDek)
                && (now - cached.loadedAtNanos()) < ttlMillis * 1_000_000L) {
            return cached.cipher();
        }

        byte[] dek = unwrap(tenantId, wrappedDek, aad);
        String keyId = dekKeyId == null || dekKeyId.isBlank() ? "tenant-" + tenantId : dekKeyId.trim();
        AesGcmCipher tenantCipher = new AesGcmCipher(dek, keyId, null, null);
        cache.put(tenantId, new CachedDek(wrappedDek, tenantCipher, now));
        return tenantCipher;
    }

    /** 租户 DEK 轮换或记录更新后主动失效。 */
    public void invalidate(long tenantId) {
        cache.remove(tenantId);
    }

    public void clear() {
        cache.clear();
    }

    int cachedTenants() {
        return cache.size();
    }

    private byte[] unwrap(long tenantId, String wrappedDek, String aad) {
        String encoded;
        try {
            encoded = kekCipher.decrypt(wrappedDek, aad);
        } catch (CryptoException ex) {
            throw new CryptoException("租户 " + tenantId + " 的 dek_cipher 无法用当前/上一代 KEK 解包", ex);
        }
        byte[] dek;
        try {
            dek = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException ex) {
            throw new CryptoException("租户 " + tenantId + " 的 DEK 不是合法 Base64", ex);
        }
        if (dek.length != DEK_LENGTH_BYTES) {
            throw new CryptoException("租户 " + tenantId + " 的 DEK 必须是 32 字节，当前为 "
                    + dek.length + " 字节");
        }
        return dek;
    }

    private record CachedDek(String wrappedDek, AesGcmCipher cipher, long loadedAtNanos) {
    }
}
