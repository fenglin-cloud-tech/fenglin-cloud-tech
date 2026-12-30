package com.fenglin.cloud.integration.webhook;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Webhook 签名（设计 02 §7.1）：
 * {@code X-FL-Signature: t=<unix>,v1=<hex hmac_sha256(secret, t + "." + rawBody)>}，
 * 接收方需校验 ±5 分钟时间窗。
 */
public final class WebhookSigner {

    private WebhookSigner() {
    }

    /**
     * 处理相关数据，入参依次为密钥、timestampSeconds 入参、请求体。
     *
     * @param secret 密钥
     *
     * @param timestampSeconds timestampSeconds 入参
     *
     * @param body 请求体
     *
     * @return 相关数据
     */
    public static String signature(String secret, long timestampSeconds, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestampSeconds + "." + body)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (InvalidKeyException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Webhook 签名失败", ex);
        }
    }

    /**
     * 处理表头，入参依次为密钥、timestampSeconds 入参、请求体。
     *
     * @param secret 密钥
     *
     * @param timestampSeconds timestampSeconds 入参
     *
     * @param body 请求体
     *
     * @return 表头
     */
    public static String header(String secret, long timestampSeconds, String body) {
        return "t=" + timestampSeconds + ",v1=" + signature(secret, timestampSeconds, body);
    }

    public static boolean verify(String secret, String header, long timestampSeconds, String body,
                                 long windowSeconds) {
        if (header == null || header.isBlank() || secret == null) {
            return false;
        }
        if (Math.abs(System.currentTimeMillis() / 1000 - timestampSeconds) > windowSeconds) {
            return false;
        }
        String expected = signature(secret, timestampSeconds, body);
        for (String part : header.split(",")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && "v1".equals(pair[0].trim())
                    && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    pair[1].trim().getBytes(StandardCharsets.UTF_8))) {
                return true;
            }
        }
        return false;
    }
}
