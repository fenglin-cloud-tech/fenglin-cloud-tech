package com.fenglin.common.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM。密文格式：Base64(nonce(12 bytes) || ciphertext || tag(16 bytes))。
 * AAD 使用资源标识（如 tenantId:table:column），防止密文跨字段搬运。
 */
public final class AesGcmCipher {

    private static final int KEY_LENGTH_BYTES = 32;
    private static final int NONCE_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;

    private final SecretKeySpec key;
    private final String keyId;
    private final SecretKeySpec previousKey;
    private final String previousKeyId;
    private final SecureRandom secureRandom = new SecureRandom();

    public AesGcmCipher(byte[] keyBytes) {
        this(keyBytes, "v1", null, null);
    }

    public AesGcmCipher(byte[] keyBytes, String keyId, byte[] previousKeyBytes, String previousKeyId) {
        if (keyBytes == null || keyBytes.length != KEY_LENGTH_BYTES) {
            throw new IllegalArgumentException("AES-256-GCM 需要 32 字节密钥");
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
        this.keyId = keyId;
        if (previousKeyBytes != null) {
            if (previousKeyBytes.length != KEY_LENGTH_BYTES) {
                throw new IllegalArgumentException("AES-256-GCM 上一代密钥需要 32 字节");
            }
            this.previousKey = new SecretKeySpec(previousKeyBytes, "AES");
            this.previousKeyId = previousKeyId;
        } else {
            this.previousKey = null;
            this.previousKeyId = null;
        }
    }

    public String getKeyId() {
        return keyId;
    }

    public String getPreviousKeyId() {
        return previousKeyId;
    }

    public String encrypt(String plaintext, String aad) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] nonce = new byte[NONCE_LENGTH_BYTES];
            secureRandom.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
            if (aad != null) {
                cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            }
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[nonce.length + encrypted.length];
            System.arraycopy(nonce, 0, payload, 0, nonce.length);
            System.arraycopy(encrypted, 0, payload, nonce.length, encrypted.length);
            return Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException ex) {
            throw new CryptoException("加密失败", ex);
        }
    }

    public String decrypt(String encoded, String aad) {
        if (encoded == null) {
            return null;
        }
        try {
            return decryptWith(key, encoded, aad);
        } catch (CryptoException currentFailure) {
            if (previousKey != null) {
                try {
                    return decryptWith(previousKey, encoded, aad);
                } catch (CryptoException previousFailure) {
                    currentFailure.addSuppressed(previousFailure);
                }
            }
            throw currentFailure;
        }
    }

    private String decryptWith(SecretKeySpec candidate, String encoded, String aad) {
        try {
            byte[] payload = Base64.getDecoder().decode(encoded);
            if (payload.length <= NONCE_LENGTH_BYTES) {
                throw new CryptoException("密文格式不合法");
            }
            byte[] nonce = new byte[NONCE_LENGTH_BYTES];
            byte[] encrypted = new byte[payload.length - NONCE_LENGTH_BYTES];
            System.arraycopy(payload, 0, nonce, 0, NONCE_LENGTH_BYTES);
            System.arraycopy(payload, NONCE_LENGTH_BYTES, encrypted, 0, encrypted.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, candidate, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
            if (aad != null) {
                cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            }
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (CryptoException ex) {
            throw ex;
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new CryptoException("解密失败：密文被篡改或 AAD 不匹配", ex);
        }
    }
}
