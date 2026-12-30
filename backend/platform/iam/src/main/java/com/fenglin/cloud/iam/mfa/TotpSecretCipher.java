package com.fenglin.cloud.iam.mfa;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.common.security.SecretPolicy;

/**
 * MFA 动态口令种子字段级加密。
 *
 * <p>新密文由 {@link KmsProvider} 加密，格式 {@code kms:v1:<keyId>:<payload>}，
 * 支持密钥轮换（旧 keyId 仍可解密）。历史 {@code enc:v1:} 密文继续用
 * {@code FL_CRYPTO_SALT} 派生的旧密钥读取，无前缀的明文按原样读取；
 * 下一次绑定/重置会自动改写为 KMS 密文，可分批完成迁移。</p>
 */
@Component
public class TotpSecretCipher {

    static final String CONTEXT = "mfa-totp";
    private static final String LEGACY_PREFIX = "enc:v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    public static final String SALT_ENV = "FL_CRYPTO_SALT";

    private final KmsProvider kmsProvider;
    private final SecretKeySpec legacyKey;

    public TotpSecretCipher(KmsProvider kmsProvider,
                            @Value("${fl.security.crypto-salt:}") String salt) {
        this.kmsProvider = kmsProvider;
        this.legacyKey = salt == null || salt.isBlank() ? null
                : new SecretKeySpec(sha256(SecretPolicy.validate(SALT_ENV, salt, 16)), "AES");
    }

    /**
     * 处理相关数据，入参依次为plain 入参。
     *
     * @param plain plain 入参
     *
     * @return 相关数据
     */
    public String encrypt(String plain) {
        return kmsProvider.encrypt(plain, CONTEXT);
    }

    /**
     * 处理相关数据，入参依次为stored 入参。
     *
     * @param stored stored 入参
     *
     * @return 相关数据
     */
    public String decrypt(String stored) {
        if (stored == null || stored.isBlank()) {
            return stored;
        }
        if (kmsProvider.isCiphertext(stored)) {
            return kmsProvider.decrypt(stored, CONTEXT);
        }
        if (!stored.startsWith(LEGACY_PREFIX)) {
            return stored;
        }
        if (legacyKey == null) {
            throw new IllegalStateException("无法解密历史 MFA 种子：FL_CRYPTO_SALT 未配置");
        }
        try {
            byte[] payload = Base64.getDecoder().decode(stored.substring(LEGACY_PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, legacyKey,
                    new GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(payload, IV_BYTES, payload.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("历史 MFA 种子解密失败：加密盐可能已轮换", ex);
        }
    }

    /**
     * 判断相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static boolean isEncrypted(String value) {
        return value != null && (value.startsWith(LEGACY_PREFIX) || value.startsWith("kms:v1:"));
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 缺少 SHA-256", ex);
        }
    }
}
