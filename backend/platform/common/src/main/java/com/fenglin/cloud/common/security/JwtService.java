package com.fenglin.cloud.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * HS256 JWT 签发与校验。
 *
 * <p>密钥仅从环境变量/挂载文件注入（{@code FL_JWT_SECRET}），缺失或弱值启动失败。
 * 支持双密钥并存轮换：签发始终使用当前主密钥，并在 JWT 头写入 {@code kid}；
 * 校验同时接受主密钥与 {@code FL_JWT_PREVIOUS_SECRETS} 中的历史密钥，
 * 待旧令牌全部过期后移除历史密钥即可完成轮换。</p>
 *
 * <p>生产环境建议进一步切换为 KMS/HSM 托管的非对称密钥（RS256/ES256）。</p>
 */
public class JwtService {

    /** 环境变量名（错误信息与运维文档保持一致）。 */
    public static final String PRIMARY_SECRET_ENV = "FL_JWT_SECRET";
    public static final String PREVIOUS_SECRETS_ENV = "FL_JWT_PREVIOUS_SECRETS";
    public static final int MIN_SECRET_LENGTH = 32;

    private static final Pattern KID_PATTERN = Pattern.compile("\"kid\"\\s*:\\s*\"([^\"]+)\"");

    private final SecretKey signingKey;
    private final String signingKid;
    private final List<SecretKey> verificationKeys;
    private final long ttlSeconds;

    public JwtService(String secret, long ttlSeconds) {
        this(secret, ttlSeconds, List.of());
    }

    public JwtService(String secret, long ttlSeconds, List<String> previousSecrets) {
        String primary = SecretPolicy.require(PRIMARY_SECRET_ENV, secret, MIN_SECRET_LENGTH);
        this.signingKey = Keys.hmacShaKeyFor(primary.getBytes(StandardCharsets.UTF_8));
        this.signingKid = kidOf(primary);
        List<SecretKey> keys = new ArrayList<>();
        keys.add(signingKey);
        if (previousSecrets != null) {
            for (String previous : previousSecrets) {
                if (previous == null || previous.isBlank()) {
                    continue;
                }
                String validated = SecretPolicy.validate(PREVIOUS_SECRETS_ENV, previous,
                        MIN_SECRET_LENGTH);
                SecretKey key = Keys.hmacShaKeyFor(validated.getBytes(StandardCharsets.UTF_8));
                if (!keys.contains(key)) {
                    keys.add(key);
                }
            }
        }
        this.verificationKeys = List.copyOf(keys);
        this.ttlSeconds = ttlSeconds;
    }

    /**
     * 处理相关数据，入参依次为claims 入参。
     *
     * @param claims claims 入参
     *
     * @return 相关数据
     */
    public String issue(JwtClaims claims) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .header().keyId(signingKid).and()
                .subject(claims.userId())
                .claim("name", claims.userName())
                .claim("cid", claims.clientId())
                .claim("roles", claims.roles())
                .claim("perms", claims.permissions())
                .claim("tv", claims.tokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)));
        if (claims.tenantId() != null && !claims.tenantId().isBlank()) {
            builder.claim("tid", claims.tenantId());
        }
        return builder.signWith(signingKey).compact();
    }

    /**
     * 解析相关数据，入参依次为访问令牌。
     *
     * @param token 访问令牌
     *
     * @return 相关数据
     */
    public JwtClaims parse(String token) {
        Claims payload = parseSigned(token);
        return new JwtClaims(
                payload.getSubject(),
                payload.get("name", String.class),
                payload.get("tid", String.class),
                payload.get("cid", String.class),
                stringList(payload.get("roles")),
                stringList(payload.get("perms")),
                intValue(payload.get("tv")));
    }

    /**
     * 签发"仅用于首次改密"的受限令牌：scope=pwd，不能访问任何业务接口。
     */
    public String issuePasswordChange(String userId, String userName, String clientId,
                                      long ttlSeconds) {
        Instant now = Instant.now();
        return Jwts.builder()
                .header().keyId(signingKid).and()
                .subject(userId)
                .claim("name", userName)
                .claim("cid", clientId)
                .claim("scope", "pwd")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(signingKey)
                .compact();
    }

    /**
     * 解析相关数据，入参依次为访问令牌。
     *
     * @param token 访问令牌
     *
     * @return 相关数据
     */
    public PasswordChangeTicket parsePasswordChange(String token) {
        Claims payload = parseSigned(token);
        if (!"pwd".equals(payload.get("scope", String.class))) {
            throw new IllegalArgumentException("不是改密令牌");
        }
        return new PasswordChangeTicket(payload.getSubject(),
                payload.get("name", String.class), payload.get("cid", String.class));
    }

    /**
     * 工单记录，作为公共平台域内部传递的数据载体。
     */
    public record PasswordChangeTicket(String userId, String userName, String clientId) {
    }

    /**
     * 签发 MFA 挑战令牌：只用于完成二次认证 / 绑定，不能访问业务接口。
     */
    public String issueMfaChallenge(String userId, String userName, String clientId,
                                    long challengeTtlSeconds) {
        Instant now = Instant.now();
        return Jwts.builder()
                .header().keyId(signingKid).and()
                .subject(userId)
                .claim("name", userName)
                .claim("cid", clientId)
                .claim("scope", "mfa")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(challengeTtlSeconds)))
                .signWith(signingKey)
                .compact();
    }

    /**
     * 解析多因子认证，入参依次为访问令牌。
     *
     * @param token 访问令牌
     *
     * @return 多因子认证
     */
    public MfaChallenge parseMfaChallenge(String token) {
        Claims payload = parseSigned(token);
        if (!"mfa".equals(payload.get("scope", String.class))) {
            throw new IllegalArgumentException("不是 MFA 挑战令牌");
        }
        return new MfaChallenge(payload.getSubject(), payload.get("name", String.class),
                payload.get("cid", String.class));
    }

    /**
     * 多因子认证记录，作为公共平台域内部传递的数据载体。
     */
    public record MfaChallenge(String userId, String userName, String clientId) {
    }

    /**
     * 按签名密钥集合依次校验：先按 kid 命中当前/历史密钥，未命中则全量尝试。
     */
    private Claims parseSigned(String token) {
        String kid = readKid(token);
        Exception failure = null;
        for (SecretKey key : verificationKeys) {
            if (kid != null && !kid.equals(kidOf(key))) {
                continue;
            }
            try {
                return Jwts.parser().verifyWith(key).build()
                        .parseSignedClaims(token).getPayload();
            } catch (RuntimeException ex) {
                failure = ex;
            }
        }
        if (kid != null && failure == null) {
            for (SecretKey key : verificationKeys) {
                try {
                    return Jwts.parser().verifyWith(key).build()
                            .parseSignedClaims(token).getPayload();
                } catch (RuntimeException ex) {
                    failure = ex;
                }
            }
        }
        throw new IllegalArgumentException("Token 签名校验失败（kid 不在有效密钥集合内）", failure);
    }

    private static String readKid(String token) {
        int dot = token.indexOf('.');
        if (dot <= 0) {
            return null;
        }
        try {
            String header = new String(Base64.getUrlDecoder()
                    .decode(token.substring(0, dot)), StandardCharsets.UTF_8);
            Matcher matcher = KID_PATTERN.matcher(header);
            return matcher.find() ? matcher.group(1) : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String kidOf(SecretKey key) {
        return kidOf(key.getEncoded());
    }

    /** kid = 密钥 SHA-256 前 8 字节的十六进制，可公开出现在 JWT 头中，不泄露密钥本身。 */
    private static String kidOf(String secret) {
        return kidOf(secret.getBytes(StandardCharsets.UTF_8));
    }

    private static String kidOf(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 缺少 SHA-256", ex);
        }
    }

    /** 当前签发密钥的 kid，用于运维核对与日志。 */
    public String activeKid() {
        return signingKid;
    }

    public long ttlSeconds() {
        return ttlSeconds;
    }

    private static List<String> stringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    private static int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ex) {
                return 0;
            }
        }
        return 0;
    }
}
