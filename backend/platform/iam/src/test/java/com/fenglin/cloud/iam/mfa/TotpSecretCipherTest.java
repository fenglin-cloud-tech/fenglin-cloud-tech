package com.fenglin.cloud.iam.mfa;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.common.crypto.KmsProviderFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MFA 种子字段加密：KMS 密文不含明文、可解密还原、历史明文与 enc:v1 兼容、弱盐启动失败。
 */
class TotpSecretCipherTest {

    private static final String SALT = "fl-test-crypto-salt-9a3f7c1e5b2d8a46";

    @Test
    void encryptsAndDecryptsViaKms(@TempDir Path tempDir) {
        TotpSecretCipher cipher = cipher(tempDir);
        String plain = "JBSWY3DPEHPK3PXP";
        String encrypted = cipher.encrypt(plain);

        assertTrue(encrypted.startsWith("kms:v1:"), encrypted);
        assertFalse(encrypted.contains(plain));
        assertNotEquals(plain, encrypted);
        assertEquals(plain, cipher.decrypt(encrypted));
    }

    @Test
    void keepsLegacyValuesReadable(@TempDir Path tempDir) {
        TotpSecretCipher cipher = cipher(tempDir);
        assertEquals("LEGACYPLAINTEXT", cipher.decrypt("LEGACYPLAINTEXT"));
        assertEquals("JBSWY3DPEHPK3PXP", cipher.decrypt(legacyCiphertext("JBSWY3DPEHPK3PXP", SALT)));
    }

    @Test
    void rejectsWeakSalt(@TempDir Path tempDir) {
        KmsProvider kms = KmsProviderFactory.create("local", tempDir.resolve("kms.properties")
                .toString(), "", SALT);
        assertThrows(IllegalArgumentException.class, () -> new TotpSecretCipher(kms, "short"));
    }

    private static TotpSecretCipher cipher(Path tempDir) {
        KmsProvider kms = KmsProviderFactory.create("local",
                tempDir.resolve("kms.properties").toString(), "", SALT);
        return new TotpSecretCipher(kms, SALT);
    }

    /** 构造历史版本 enc:v1 密文，验证灰度迁移期间仍可读取。 */
    private static String legacyCiphertext(String plain, String salt) {
        try {
            byte[] key = MessageDigest.getInstance("SHA-256")
                    .digest(salt.getBytes(StandardCharsets.UTF_8));
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return "enc:v1:" + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
