package com.fenglin.auth.service;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * RFC 6238 TOTP：SHA-1、30 秒步长、6 位数字。
 * 不依赖外部服务，允许调用方指定漂移窗口；成功结果带步数用于防重放。
 */
@Component
public class TotpService {

    public static final int STEP_SECONDS = 30;
    public static final int DIGITS = 6;
    private static final String ALGORITHM = "HmacSHA1";
    private static final char[] BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    private final SecureRandom secureRandom = new SecureRandom();

    public String generateSecret() {
        byte[] bytes = new byte[20];
        secureRandom.nextBytes(bytes);
        return base32Encode(bytes);
    }

    public String otpauthUri(String issuer, String account, String secret) {
        String label = URLEncoder.encode(issuer + ":" + account, StandardCharsets.UTF_8);
        return "otpauth://totp/" + label
                + "?secret=" + secret
                + "&issuer=" + URLEncoder.encode(issuer, StandardCharsets.UTF_8)
                + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + STEP_SECONDS;
    }

    public long currentStep() {
        return System.currentTimeMillis() / 1000 / STEP_SECONDS;
    }

    /**
     * 校验 6 位验证码。lastStep 非空时拒绝早于该步数的码，避免旧时间窗重放；
     * 同一步数允许用于新的单次挑战/敏感操作（挑战本身已单次消费）。
     */
    public VerifyResult verify(String secret, String rawCode, int window, Long lastStep, long nowEpochSecond) {
        String code = normalizeCode(rawCode);
        if (code == null) {
            return new VerifyResult(false, -1);
        }
        long currentStep = nowEpochSecond / STEP_SECONDS;
        for (int offset = -window; offset <= window; offset++) {
            long step = currentStep + offset;
            if (step < 0) {
                continue;
            }
            if (lastStep != null && step < lastStep) {
                continue;
            }
            String expected = codeAt(secret, step);
            if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    code.getBytes(StandardCharsets.US_ASCII))) {
                return new VerifyResult(true, step);
            }
        }
        return new VerifyResult(false, -1);
    }

    public String normalizeCode(String rawCode) {
        if (rawCode == null) {
            return null;
        }
        String code = rawCode.replace(" ", "").replace("-", "");
        if (!code.matches("\\d{6}")) {
            return null;
        }
        return code;
    }

    public String codeAt(String secret, long step) {
        byte[] key = base32Decode(secret);
        byte[] counter = ByteBuffer.allocate(8).putLong(step).array();
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key, ALGORITHM));
            byte[] hash = mac.doFinal(counter);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % 1_000_000;
            return String.format("%06d", otp);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("TOTP 计算失败", e);
        }
    }

    private String base32Encode(byte[] bytes) {
        StringBuilder out = new StringBuilder((bytes.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : bytes) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                out.append(BASE32[(buffer >> (bitsLeft - 5)) & 0x1F]);
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            out.append(BASE32[(buffer << (5 - bitsLeft)) & 0x1F]);
        }
        return out.toString();
    }

    private byte[] base32Decode(String value) {
        String normalized = value == null ? "" : value.trim().replace("=", "").toUpperCase();
        int buffer = 0;
        int bitsLeft = 0;
        byte[] out = new byte[normalized.length() * 5 / 8];
        int index = 0;
        for (char c : normalized.toCharArray()) {
            int val = indexOf(c);
            if (val < 0) {
                throw new IllegalArgumentException("非法 Base32 密钥");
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

    private int indexOf(char c) {
        for (int i = 0; i < BASE32.length; i++) {
            if (BASE32[i] == c) {
                return i;
            }
        }
        return -1;
    }

    public record VerifyResult(boolean valid, long step) {
    }
}
