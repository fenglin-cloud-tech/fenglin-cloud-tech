package com.fenglin.common.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

/**
 * 解析当前/上一代数据密钥。
 *
 * <p>生产环境（prod profile）必须显式注入 32 字节 Base64 密钥；缺失、长度不对或仍使用
 * 仓库内置开发密钥时直接启动失败。非生产环境允许回退到开发密钥，但会打印 WARN。</p>
 */
public final class CryptoKeyMaterial {

    private static final Logger log = LoggerFactory.getLogger(CryptoKeyMaterial.class);

    public static final String DEV_KEY_BASE64 = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    public static final byte[] DEV_KEY_BYTES =
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private final String keyId;
    private final byte[] key;
    private final String previousKeyId;
    private final byte[] previousKey;

    private CryptoKeyMaterial(String keyId, byte[] key, String previousKeyId, byte[] previousKey) {
        this.keyId = keyId;
        this.key = key;
        this.previousKeyId = previousKeyId;
        this.previousKey = previousKey;
    }

    public static CryptoKeyMaterial resolve(FenglinCryptoProperties properties, boolean production) {
        String configured = properties.getDataKeyBase64();
        byte[] current;
        String currentId = hasText(properties.getKeyId()) ? properties.getKeyId().trim() : "v1";

        if (!hasText(configured)) {
            if (production) {
                throw new IllegalStateException(
                        "生产环境必须注入 FENGLIN_CRYPTO_DATA_KEY（32 字节 Base64），禁止使用内置开发密钥");
            }
            current = DEV_KEY_BYTES.clone();
            currentId = "dev";
            log.warn("未注入 FENGLIN_CRYPTO_DATA_KEY，非生产环境回退到内置开发密钥 keyId=dev");
        } else {
            current = decode(configured, "fenglin.crypto.data-key-base64");
            if (production && Arrays.equals(current, DEV_KEY_BYTES)) {
                throw new IllegalStateException(
                        "生产环境禁止使用仓库内置开发密钥，请注入独立的 FENGLIN_CRYPTO_DATA_KEY");
            }
            if (!production && Arrays.equals(current, DEV_KEY_BYTES)) {
                log.warn("当前使用仓库内置开发密钥，仅允许本地/CI 使用；生产环境会拒绝启动");
            }
        }

        byte[] previous = null;
        String previousId = null;
        if (hasText(properties.getPreviousDataKeyBase64())) {
            previous = decode(properties.getPreviousDataKeyBase64(), "fenglin.crypto.previous-data-key-base64");
            if (production && Arrays.equals(previous, DEV_KEY_BYTES)) {
                throw new IllegalStateException("生产环境禁止把仓库内置开发密钥用作上一代密钥");
            }
            if (!Arrays.equals(previous, current)) {
                previousId = hasText(properties.getPreviousKeyId())
                        ? properties.getPreviousKeyId().trim() : "previous";
            } else {
                previous = null;
            }
        }

        return new CryptoKeyMaterial(currentId, current, previousId, previous);
    }

    private static byte[] decode(String value, String property) {
        try {
            byte[] decoded = Base64.getDecoder().decode(value.trim());
            if (decoded.length != 32) {
                throw new IllegalStateException(property + " 必须是 32 字节 AES-256 密钥，当前为 "
                        + decoded.length + " 字节");
            }
            return decoded;
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(property + " 不是合法 Base64", ex);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public String getKeyId() {
        return keyId;
    }

    public byte[] getKey() {
        return key.clone();
    }

    public String getPreviousKeyId() {
        return previousKeyId;
    }

    public byte[] getPreviousKey() {
        return previousKey == null ? null : previousKey.clone();
    }
}
