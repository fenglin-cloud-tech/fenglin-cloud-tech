package com.fenglin.message.ws;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线会话登记：每个连接作为 Redis 有序集合成员写入，score 为最近一次心跳时间。
 *
 * <p>为什么用有序集合而不是集合 + key TTL：同一用户的 key 会被存活实例持续续期，
 * 若只给整个 key 设 TTL，崩溃实例的成员会跟着被续期、永远不会过期，假在线时间不受控。
 * 有序集合按成员 score 淘汰：成员停止刷新后，超过 TTL 即被任意实例在读写时剪除。</p>
 *
 * <p>假在线窗口 = onlineTtl（默认 30s，刷新间隔默认 10s，均可配置）。
 * Redis 不可用时退回本机连接判断，并通过 {@link WsRedisFallback} 打点与 ERROR 日志标记降级。</p>
 */
@Component
public class WsSessionRegistry {

    private static final String KEY_PREFIX = "fenglin:ws:presence:";

    private final StringRedisTemplate redis;
    private final WsRedisFallback fallback;
    private final Duration onlineTtl;
    private final String instanceId = UUID.randomUUID().toString().substring(0, 8);
    /** key -> 本实例注册的成员，用于周期刷新 score 与下线清理 */
    private final Map<String, Set<String>> localMembers = new ConcurrentHashMap<>();

    public WsSessionRegistry(StringRedisTemplate redis,
                             WsRedisFallback fallback,
                             @Value("${fenglin.message.ws-online-ttl:PT30S}") Duration onlineTtl) {
        this.redis = redis;
        this.fallback = fallback;
        this.onlineTtl = onlineTtl;
    }

    public void register(long tenantId, long userId, String sessionId) {
        String key = key(tenantId, userId);
        String member = member(sessionId);
        localMembers.computeIfAbsent(key, ignored -> ConcurrentHashMap.newKeySet()).add(member);
        try {
            redis.opsForZSet().add(key, member, System.currentTimeMillis());
            redis.expire(key, onlineTtl);
            fallback.success();
        } catch (RuntimeException ex) {
            fallback.failure("presence-register", ex);
        }
    }

    public void unregister(long tenantId, long userId, String sessionId) {
        String key = key(tenantId, userId);
        String member = member(sessionId);
        Set<String> members = localMembers.get(key);
        if (members != null) {
            members.remove(member);
            if (members.isEmpty()) {
                localMembers.remove(key, members);
            }
        }
        try {
            Long removed = redis.opsForZSet().remove(key, member);
            if (removed != null && removed > 0) {
                Long remaining = redis.opsForZSet().zCard(key);
                if (remaining != null && remaining == 0) {
                    redis.delete(key);
                }
            }
            fallback.success();
        } catch (RuntimeException ex) {
            fallback.failure("presence-unregister", ex);
        }
    }

    public boolean isOnline(long tenantId, long userId) {
        String key = key(tenantId, userId);
        try {
            long now = System.currentTimeMillis();
            pruneExpired(key, now);
            Long size = redis.opsForZSet().zCard(key);
            fallback.success();
            return size != null && size > 0;
        } catch (RuntimeException ex) {
            fallback.failure("presence-read", ex);
            return hasLocal(tenantId, userId);
        }
    }

    /** 周期刷新本实例成员的 score，并顺带剪除已过期成员（含崩溃实例残留）。 */
    @Scheduled(fixedDelayString = "${fenglin.message.ws-online-refresh-ms:10000}")
    public void refreshLocalOnlineKeys() {
        long now = System.currentTimeMillis();
        localMembers.forEach((key, members) -> {
            if (members.isEmpty()) {
                return;
            }
            try {
                for (String member : members) {
                    redis.opsForZSet().add(key, member, now);
                }
                pruneExpired(key, now);
                redis.expire(key, onlineTtl);
                fallback.success();
            } catch (RuntimeException ex) {
                fallback.failure("presence-refresh", ex);
            }
        });
    }

    private void pruneExpired(String key, long now) {
        redis.opsForZSet().removeRangeByScore(key, Double.NEGATIVE_INFINITY,
                now - onlineTtl.toMillis());
    }

    private boolean hasLocal(long tenantId, long userId) {
        Set<String> members = localMembers.get(key(tenantId, userId));
        return members != null && !members.isEmpty();
    }

    private String member(String sessionId) {
        return instanceId + ":" + sessionId;
    }

    private String key(long tenantId, long userId) {
        return KEY_PREFIX + tenantId + ":" + userId;
    }
}
