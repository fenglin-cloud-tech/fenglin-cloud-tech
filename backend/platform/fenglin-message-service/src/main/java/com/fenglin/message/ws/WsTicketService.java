package com.fenglin.message.ws;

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
 * WebSocket 握手票据：浏览器 WebSocket API 不能设置 Authorization 头，
 * 改为先调用已鉴权的 HTTP 接口领取短时票据，再把它放到握手 query。
 * 票据绑定租户、用户、端别与随机 jti，并用 HMAC-SHA256 签名，不裸传身份；
 * 握手校验通过即用 Redis SETNX + TTL 原子消费 jti，同一张票据跨实例也只能握手一次。
 * Redis 不可用时退回本实例内存去重，并通过 {@link WsRedisFallback} 显式标记降级。
 */
@Component
public class WsTicketService {

    private static final long TTL_SECONDS = 60;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String JTI_KEY_PREFIX = "fenglin:ws:ticket:jti:";
    private static final int CONSUMED_CLEANUP_THRESHOLD = 256;

    private final byte[] signingKey;
    private final StringRedisTemplate redis;
    private final WsRedisFallback fallback;

    /** Redis 降级时的本实例兜底：jti -> 过期时间（秒） */
    private final Map<String, Long> consumedLocal = new ConcurrentHashMap<>();

    public WsTicketService(@Value("${fenglin.message.ws-ticket-secret:}") String secret,
                           StringRedisTemplate redis,
                           WsRedisFallback fallback) {
        if (secret == null || secret.isBlank()) {
            // 明确失败：随机密钥会让多实例间的票据互不认账，且重启后已签发票据全部失效
            throw new IllegalStateException(
                    "未配置 fenglin.message.ws-ticket-secret；请通过环境变量 FENGLIN_WS_TICKET_SECRET "
                            + "注入各实例一致的密钥（本地开发请激活 dev profile）");
        }
        this.signingKey = secret.getBytes(StandardCharsets.UTF_8);
        this.redis = redis;
        this.fallback = fallback;
    }

    public String issue(long tenantId, long userId, String clientType) {
        long expiresAt = Instant.now().getEpochSecond() + TTL_SECONDS;
        String payload = tenantId + ":" + userId + ":" + clientType + ":" + expiresAt
                + ":" + UUID.randomUUID();
        String body = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + sign(body);
    }

    /** 校验签名、有效期并消费 jti；任何一项不通过都返回 null，不抛异常。 */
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
            if (parts.length != 5) {
                return null;
            }
            long tenantId = Long.parseLong(parts[0]);
            long userId = Long.parseLong(parts[1]);
            String clientType = parts[2];
            long expiresAt = Long.parseLong(parts[3]);
            String jti = parts[4];
            long now = Instant.now().getEpochSecond();
            if (expiresAt < now || jti.isBlank()) {
                return null;
            }
            if (!consume(jti, expiresAt, now)) {
                return null;
            }
            return new Identity(tenantId, userId, clientType);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public long ttlSeconds() {
        return TTL_SECONDS;
    }

    /**
     * 消费 jti：Redis SETNX 原子占位，首次返回 true，重复使用（含其它实例已用过）返回 false。
     * 键 TTL 取票据剩余有效期，过期自动清理，不需要额外清理任务。
     */
    private boolean consume(String jti, long expiresAt, long now) {
        long ttlSeconds = Math.max(1, expiresAt - now);
        try {
            Boolean firstUse = redis.opsForValue()
                    .setIfAbsent(JTI_KEY_PREFIX + jti, "1", Duration.ofSeconds(ttlSeconds));
            fallback.success();
            return Boolean.TRUE.equals(firstUse);
        } catch (RuntimeException ex) {
            fallback.failure("ticket-replay", ex);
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
            throw new IllegalStateException("WebSocket 票据签名失败", ex);
        }
    }

    public record Identity(long tenantId, long userId, String clientType) {
    }
}
