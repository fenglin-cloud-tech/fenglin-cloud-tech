package com.fenglin.cloud.iam.mfa;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * RFC 6238 TOTP（HMAC-SHA1，6 位，30 秒步长）实现。
 * 不引入第三方依赖，便于私有化离线部署与安全审计。
 */
public class TotpService {

    private static final char[] BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final int DIGITS = 6;
    private static final long STEP_SECONDS = 30;
    private static final int SECRET_BYTES = 20;

    private final int window;
    private final SecureRandom random = new SecureRandom();

    public TotpService(int window) {
        this.window = Math.max(0, window);
    }

    /**
     * 处理密钥。
     *
     * @return 密钥
     */
    public String generateSecret() {
        byte[] bytes = new byte[SECRET_BYTES];
        random.nextBytes(bytes);
        return base32Encode(bytes);
    }

    /**
     * 处理编码，入参依次为密钥、epochSecond 入参。
     *
     * @param secret 密钥
     *
     * @param epochSecond epochSecond 入参
     *
     * @return 编码
     */
    public String code(String secret, long epochSecond) {
        return codeForCounter(secret, epochSecond / STEP_SECONDS);
    }

    /**
     * 核验相关数据，入参依次为密钥、编码、epochSecond 入参。
     *
     * @param secret 密钥
     *
     * @param code 编码
     *
     * @param epochSecond epochSecond 入参
     *
     * @return 相关数据
     */
    public boolean verify(String secret, String code, long epochSecond) {
        if (secret == null || code == null || code.isBlank()) {
            return false;
        }
        String normalized = code.replace(" ", "");
        long counter = epochSecond / STEP_SECONDS;
        for (int offset = -window; offset <= window; offset++) {
            if (MessageDigest.isEqual(codeForCounter(secret, counter + offset)
                    .getBytes(StandardCharsets.UTF_8), normalized.getBytes(StandardCharsets.UTF_8))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 处理相关数据，入参依次为issuer 入参、账号、密钥。
     *
     * @param issuer issuer 入参
     *
     * @param account 账号
     *
     * @param secret 密钥
     *
     * @return 相关数据
     */
    public String otpauthUri(String issuer, String account, String secret) {
        String label = urlEncode(issuer + ":" + account);
        return "otpauth://totp/" + label
                + "?secret=" + secret
                + "&issuer=" + urlEncode(issuer)
                + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + STEP_SECONDS;
    }

    private String codeForCounter(String secret, long counter) {
        byte[] key = base32Decode(secret);
        byte[] data = new byte[8];
        for (int i = 7; i >= 0; i--) {
            data[i] = (byte) (counter & 0xFF);
            counter >>= 8;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(data);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % 1_000_000;
            return String.format("%06d", otp);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("TOTP 计算失败", ex);
        }
    }

    static String base32Encode(byte[] bytes) {
        StringBuilder result = new StringBuilder((bytes.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : bytes) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                result.append(BASE32[(buffer >> (bitsLeft - 5)) & 0x1F]);
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            result.append(BASE32[(buffer << (5 - bitsLeft)) & 0x1F]);
        }
        return result.toString();
    }

    static byte[] base32Decode(String value) {
        String normalized = value.replace("=", "").replace(" ", "").toUpperCase();
        int buffer = 0;
        int bitsLeft = 0;
        byte[] out = new byte[normalized.length() * 5 / 8];
        int index = 0;
        for (char c : normalized.toCharArray()) {
            int val = indexOf(c);
            if (val < 0) {
                throw new IllegalArgumentException("非法 Base32 字符：" + c);
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out[index++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return out;
    }

    private static int indexOf(char c) {
        for (int i = 0; i < BASE32.length; i++) {
            if (BASE32[i] == c) {
                return i;
            }
        }
        return -1;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
