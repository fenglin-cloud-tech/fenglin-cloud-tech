package com.fenglin.collab.support;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * COL-07 二期：实时协同活跃会话标记。
 *
 * <p>collab-rt 在房间内有 EDITOR 连接时定期调用内部 session 接口续期，
 * collab-service 用 Redis key + TTL 判断文档是否处于活跃协同状态；
 * 活跃期间拒绝旧版整篇 PUT，避免覆盖实时协同结果。</p>
 *
 * <p>Redis 不可用时只记录告警并放行旧链路，不影响文档主链。</p>
 */
@Component
public class RtActiveSessionService {

    private static final String KEY_PREFIX = "collab:rt:active:";
    private static final Duration DEFAULT_TTL = Duration.ofSeconds(90);
    private static final Duration MIN_TTL = Duration.ofSeconds(10);
    private static final Duration MAX_TTL = Duration.ofSeconds(600);

    private final StringRedisTemplate redis;

    public RtActiveSessionService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 续期活跃标记；ttlSeconds 为空时使用 90 秒默认值，并限制在 10-600 秒。 */
    public void touch(long tenantId, String docId, long userId, Integer ttlSeconds) {
        Duration ttl = ttlSeconds == null ? DEFAULT_TTL
                : Duration.ofSeconds(Math.max(MIN_TTL.getSeconds(), Math.min(ttlSeconds, MAX_TTL.getSeconds())));
        try {
            redis.opsForValue().set(key(tenantId, docId), String.valueOf(userId), ttl);
        } catch (RuntimeException ex) {
            // 在线状态是辅助判断，Redis 故障时不能阻塞协同写回链路。
            System.err.println("[collab] 实时协同活跃标记写入失败: " + ex.getMessage());
        }
    }

    /** 文档是否存在活跃协同会话；Redis 异常时返回 false（退回旧链路）。 */
    public boolean isActive(long tenantId, String docId) {
        try {
            return Boolean.TRUE.equals(redis.hasKey(key(tenantId, docId)));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private String key(long tenantId, String docId) {
        return KEY_PREFIX + tenantId + ":" + docId.toLowerCase();
    }
}
