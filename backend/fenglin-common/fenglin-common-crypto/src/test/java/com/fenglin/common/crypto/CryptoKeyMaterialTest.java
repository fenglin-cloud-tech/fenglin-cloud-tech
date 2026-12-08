package com.fenglin.common.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CryptoKeyMaterialTest {

    @Test
    void devProfileFallsBackToDevKey() {
        FenglinCryptoProperties properties = new FenglinCryptoProperties();

        CryptoKeyMaterial material = CryptoKeyMaterial.resolve(properties, false);

        assertThat(material.getKeyId()).isEqualTo("dev");
        assertThat(material.getKey()).isEqualTo(CryptoKeyMaterial.DEV_KEY_BYTES);
    }

    @Test
    void prodProfileRejectsMissingKey() {
        FenglinCryptoProperties properties = new FenglinCryptoProperties();

        assertThatThrownBy(() -> CryptoKeyMaterial.resolve(properties, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("FENGLIN_CRYPTO_DATA_KEY");
    }

    @Test
    void prodProfileRejectsBuiltInDevKey() {
        FenglinCryptoProperties properties = new FenglinCryptoProperties();
        properties.setDataKeyBase64(CryptoKeyMaterial.DEV_KEY_BASE64);

        assertThatThrownBy(() -> CryptoKeyMaterial.resolve(properties, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("内置开发密钥");
    }

    @Test
    void rejectsWrongLengthKey() {
        FenglinCryptoProperties properties = new FenglinCryptoProperties();
        properties.setDataKeyBase64("c2hvcnQ=");

        assertThatThrownBy(() -> CryptoKeyMaterial.resolve(properties, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 字节");
    }

    @Test
    void previousKeySupportsDualRead() {
        String newKey = "abcdefghijklmnopqrstuvwxyz012345";
        String oldKey = "0123456789abcdef0123456789abcdef";
        FenglinCryptoProperties properties = new FenglinCryptoProperties();
        properties.setDataKeyBase64(java.util.Base64.getEncoder()
                .encodeToString(newKey.getBytes(StandardCharsets.UTF_8)));
        properties.setPreviousDataKeyBase64(java.util.Base64.getEncoder()
                .encodeToString(oldKey.getBytes(StandardCharsets.UTF_8)));
        properties.setKeyId("v2");
        properties.setPreviousKeyId("v1");

        CryptoKeyMaterial material = CryptoKeyMaterial.resolve(properties, false);

        AesGcmCipher oldCipher = new AesGcmCipher(oldKey.getBytes(StandardCharsets.UTF_8));
        String ciphertext = oldCipher.encrypt("13800000000", "1:hub_user:mobile_enc");
        AesGcmCipher enabled = new AesGcmCipher(material.getKey(), material.getKeyId(),
                material.getPreviousKey(), material.getPreviousKeyId());

        assertThat(enabled.getKeyId()).isEqualTo("v2");
        assertThat(enabled.getPreviousKeyId()).isEqualTo("v1");
        assertThat(enabled.decrypt(ciphertext, "1:hub_user:mobile_enc")).isEqualTo("13800000000");
    }
}
