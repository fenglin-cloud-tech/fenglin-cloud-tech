package com.fenglin.collab.ws;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 文档房间 WebSocket 握手票据：沿用平台消息服务的票据机制
 * （已鉴权 HTTP 接口签发、HMAC-SHA256 签名、Redis SETNX 原子消费一次性 jti），
 * 额外把文档 ID 绑进票据，避免票据被替换到其它文档房间。
 *
 * <p>浏览器 WebSocket API 不能设置 Authorization 头，因此握手用一次性短时票据替代裸传身份；
 * 票据本身不携带任何可直接使用的身份字段，服务端校验签名通过后才还原租户/用户/文档。</p>
 */
@Component
public class CollabWsTicketService {

    private static final long TTL_SECONDS = 60;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String JTI_KEY_PREFIX = "fenglin:collab:ws:ticket:jti:";
    private static final int CONSUMED_CLEANUP_THRESHOLD = 256;

    private final byte[] signingKey;
    private final StringRedisTemplate redis;

    /** Redis 降级时的本实例兜底：jti -> 过期时间（秒） */
    private final Map<String, Long> consumedLocal = new ConcurrentHashMap<>();

    public CollabWsTicketService(@Value("${fenglin.collab.ws-ticket-secret:}") String secret,
                                 StringRedisTemplate redis) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "未配置 fenglin.collab.ws-ticket-secret；请通过环境变量 FENGLIN_WS_TICKET_SECRET "
                            + "注入各实例一致的密钥（本地开发请激活 dev profile）");
        }
        this.signingKey = secret.getBytes(StandardCharsets.UTF_8);
        this.redis = redis;
    }

    public String issue(long tenantId, long userId, String clientType, String docId) {
        long expiresAt = Instant.now().getEpochSecond() + TTL_SECONDS;
        String payload = tenantId + ":" + userId + ":" + clientType + ":" + docId + ":"
                + expiresAt + ":" + UUID.randomUUID();
        String body = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + sign(body);
    }

    /** 校验签名、有效期、文档绑定并消费 jti；任何一项不通过都返回 null，不抛异常。 */
    public Identity verify(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return null;
        }
        int dot = ticket.indexOf('.');
        if (dot <= 0 || dot == ticket.length() - 1) {
            return null;
        }
        String body = ticket.substring(0, dot);
        String signature = ticket.substring(dot + 1);
        byte[] expected = sign(body).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        try {
            String payload = new String(Base64.getUrlDecoder().decode(body), StandardCharsets.UTF_8);
            String[] parts = payload.split(":");
            if (parts.length != 6) {
                return null;
            }
            long tenantId = Long.parseLong(parts[0]);
            long userId = Long.parseLong(parts[1]);
            String clientType = parts[2];
            String docId = parts[3];
            long expiresAt = Long.parseLong(parts[4]);
            String jti = parts[5];
            long now = Instant.now().getEpochSecond();
            if (expiresAt < now || jti.isBlank() || docId.isBlank()) {
                return null;
            }
            if (!consume(jti, expiresAt, now)) {
                return null;
            }
            return new Identity(tenantId, userId, clientType, docId);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public long ttlSeconds() {
        return TTL_SECONDS;
    }

    private boolean consume(String jti, long expiresAt, long now) {
        long ttlSeconds = Math.max(1, expiresAt - now);
        try {
            Boolean firstUse = redis.opsForValue()
                    .setIfAbsent(JTI_KEY_PREFIX + jti, "1", Duration.ofSeconds(ttlSeconds));
            return Boolean.TRUE.equals(firstUse);
        } catch (RuntimeException ex) {
            return consumeLocal(jti, expiresAt, now);
        }
    }

    private boolean consumeLocal(String jti, long expiresAt, long now) {
        if (consumedLocal.size() > CONSUMED_CLEANUP_THRESHOLD) {
            consumedLocal.values().removeIf(expiry -> expiry < now);
        }
        return consumedLocal.putIfAbsent(jti, expiresAt) == null;
    }

    private String sign(String body) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingKey, HMAC_ALGORITHM));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("云协 WebSocket 票据签名失败", ex);
        }
    }

    public record Identity(long tenantId, long userId, String clientType, String docId) {
    }
}
