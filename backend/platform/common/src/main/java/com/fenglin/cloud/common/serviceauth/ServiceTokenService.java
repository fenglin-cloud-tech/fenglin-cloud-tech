package com.fenglin.cloud.common.serviceauth;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 服务令牌（HMAC-SHA256）签发与校验。
 *
 * <p>令牌格式：{@code FLS1.<caller>.<expEpochSecond>.<nonce>.<base64url(hmac)>}，
 * HMAC 覆盖 {@code FLS1|caller|exp|nonce}。校验包含签名、有效期、时钟偏移、
 * 调用方白名单与 nonce 防重放（内存缓存，集群部署需替换为共享缓存）。</p>
 *
 * <p>与 mTLS 的取舍见 {@code docs/compliance/05-技术加固/服务间认证实施方案.md}：
 * 服务令牌改动小、可随编排 Secret 下发，适合当前 Spring Cloud 网关 + 服务直连形态；
 * mTLS 需要为 19 个服务签发与轮换证书，待私有化交付有证书基础设施后再叠加。</p>
 */
public class ServiceTokenService {

    public static final String HEADER = "X-FL-Service-Token";
    public static final String CALLER_HEADER = "X-FL-Service-Caller";
    private static final String PREFIX = "FLS1";
    private static final long MAX_NONCE_CACHE = 20_000;

    private final ServiceAuthProperties properties;
    private final byte[] secret;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> seenNonces = new ConcurrentHashMap<>();

    public ServiceTokenService(ServiceAuthProperties properties) {
        this.properties = properties;
        String configured = properties.getSecret();
        if (properties.isEnabled() && (configured == null || configured.length() < 32)) {
            throw new IllegalArgumentException("安全配置缺失：服务间认证已开启，但 "
                    + "FL_SERVICE_AUTH_SECRET 未配置或长度不足 32 字符");
        }
        this.secret = configured == null ? new byte[0]
                : configured.getBytes(StandardCharsets.UTF_8);
    }

    public boolean enabled() {
        return properties.isEnabled();
    }

    /** 供出站客户端使用：未启用服务间认证时返回 null，调用方不附加请求头。 */
    public String tokenOrNull() {
        return enabled() ? issue() : null;
    }

    /** 以本服务身份签发令牌，供调用其他服务时放入 {@link #HEADER}。 */
    public String issue() {
        return issue(properties.getServiceId(), properties.getTokenTtlSeconds());
    }

    /**
     * 处理相关数据，入参依次为caller 入参、ttlSeconds 入参。
     *
     * @param caller caller 入参
     *
     * @param ttlSeconds ttlSeconds 入参
     *
     * @return 相关数据
     */
    public String issue(String caller, long ttlSeconds) {
        long expiresAt = Instant.now().getEpochSecond() + ttlSeconds;
        String nonce = randomNonce();
        return PREFIX + "." + caller + "." + expiresAt + "." + nonce + "." + sign(caller, expiresAt,
                nonce);
    }

    /**
     * 校验令牌。
     *
     * @return 调用方标识
     * @throws ServiceAuthException 校验失败（消息可直接用于 401 响应，不泄露细节）
     */
    public String verify(String token) {
        if (!properties.isEnabled()) {
            return "disabled";
        }
        if (token == null || token.isBlank()) {
            throw new ServiceAuthException("缺少服务令牌");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 5 || !PREFIX.equals(parts[0])) {
            throw new ServiceAuthException("服务令牌格式不合法");
        }
        String caller = parts[1];
        long expiresAt;
        try {
            expiresAt = Long.parseLong(parts[2]);
        } catch (NumberFormatException ex) {
            throw new ServiceAuthException("服务令牌格式不合法");
        }
        String nonce = parts[3];
        String expected = sign(caller, expiresAt, nonce);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                parts[4].getBytes(StandardCharsets.UTF_8))) {
            throw new ServiceAuthException("服务令牌签名校验失败");
        }
        long now = Instant.now().getEpochSecond();
        if (expiresAt + properties.getClockSkewSeconds() < now) {
            throw new ServiceAuthException("服务令牌已过期");
        }
        if (expiresAt - properties.getTokenTtlSeconds() - properties.getClockSkewSeconds() > now) {
            throw new ServiceAuthException("服务令牌签发时间不合法");
        }
        List<String> allowed = properties.allowedCallerList();
        if (!allowed.contains("*") && !allowed.contains(caller)) {
            throw new ServiceAuthException("调用方不在白名单：" + caller);
        }
        if (seenNonces.putIfAbsent(caller + "|" + nonce, expiresAt) != null) {
            throw new ServiceAuthException("服务令牌重复使用（疑似重放）");
        }
        purgeExpired(now);
        return caller;
    }

    private void purgeExpired(long now) {
        if (seenNonces.size() < MAX_NONCE_CACHE / 2) {
            return;
        }
        seenNonces.entrySet().removeIf(entry -> entry.getValue()
                + properties.getClockSkewSeconds() < now);
    }

    private String sign(String caller, long expiresAt, String nonce) {
        String canonical = PREFIX + "|" + caller + "|" + expiresAt + "|" + nonce;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("服务令牌签名失败", ex);
        }
    }

    private String randomNonce() {
        byte[] bytes = new byte[12];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /** 服务令牌校验失败的受控异常。 */
    public static class ServiceAuthException extends RuntimeException {
        public ServiceAuthException(String message) {
            super(message);
        }
    }
}
