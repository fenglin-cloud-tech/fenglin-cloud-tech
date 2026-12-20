package com.fenglin.cloud.common.crypto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地 KMS：密文自描述 keyId、轮换后旧密文可解、AAD 绑定用途、HMAC 与持久化。
 */
class LocalKmsProviderTest {

    private static final String SALT = "fl-test-crypto-salt-9a3f7c1e5b2d8a46";

    @Test
    void encryptDecryptAndRotate(@TempDir Path tempDir) throws Exception {
        Path keyFile = tempDir.resolve("kms.properties");
        KmsProvider provider = KmsProviderFactory.create("local", keyFile.toString(), "",
                SALT);

        assertTrue(Files.exists(keyFile), "首次启动应生成密钥库");
        String firstKeyId = provider.activeKey().keyId();
        String ciphertext = provider.encrypt("JBSWY3DPEHPK3PXP", "mfa-totp");

        assertTrue(ciphertext.startsWith("kms:v1:" + firstKeyId + ":"), ciphertext);
        assertFalse(ciphertext.contains("JBSWY3DPEHPK3PXP"));
        assertEquals("JBSWY3DPEHPK3PXP", provider.decrypt(ciphertext, "mfa-totp"));

        // AAD 不匹配必须解密失败，防止密文跨用途重放
        assertThrows(IllegalStateException.class,
                () -> provider.decrypt(ciphertext, "another-purpose"));

        KmsKeyRef rotated = provider.rotate("unit-test");
        assertNotEquals(firstKeyId, rotated.keyId());
        assertEquals(2, provider.keys().size());

        // 旧密文在轮换后仍可解；新密文使用新 keyId
        assertEquals("JBSWY3DPEHPK3PXP", provider.decrypt(ciphertext, "mfa-totp"));
        String newCiphertext = provider.encrypt("NEWSECRET", "mfa-totp");
        assertTrue(newCiphertext.startsWith("kms:v1:" + rotated.keyId() + ":"));

        // 重启后密钥库可继续解密
        KmsProvider reloaded = KmsProviderFactory.create("local", keyFile.toString(), "",
                SALT);
        assertEquals(rotated.keyId(), reloaded.activeKey().keyId());
        assertEquals("NEWSECRET", reloaded.decrypt(newCiphertext, "mfa-totp"));
        assertEquals("JBSWY3DPEHPK3PXP", reloaded.decrypt(ciphertext, "mfa-totp"));
    }

    @Test
    void envBackendAndHmac(@TempDir Path tempDir) {
        KmsProvider provider = KmsProviderFactory.create("local", "", "",
                SALT);
        assertEquals("local-bootstrap", provider.providerId());
        String hmac = provider.hmacHex(SmCrypto.utf8("anchor"), "HMAC-SHA256");
        assertEquals(64, hmac.length());
        assertNotEquals(hmac, provider.hmacHex(SmCrypto.utf8("anchor"), "HMAC-SM3"));
    }

    @Test
    void missingKeyMaterialFailsFast() {
        assertThrows(IllegalArgumentException.class,
                () -> KmsProviderFactory.create("local", "", "", ""));
    }

    @Test
    void cloudBackendRequiresAdapter() {
        assertThrows(IllegalArgumentException.class,
                () -> KmsProviderFactory.create("cloud", "", "", SALT));
    }
}
