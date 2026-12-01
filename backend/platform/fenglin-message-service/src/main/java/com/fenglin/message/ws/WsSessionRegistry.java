package com.fenglin.message.ws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线会话登记：本机连接写入 Redis Set（成员 = 实例标识:sessionId），并周期刷新 TTL。
 * 这样任一实例都能判断用户是否在线；实例异常退出时集合会在 TTL 后自然过期。
 * Redis 不可用时退回本机连接判断，保证单实例仍可用。
 */
@Component
public class WsSessionRegistry {

    private static final Logger log = LoggerFactory.getLogger(WsSessionRegistry.class);
    private static final long ONLINE_TTL_SECONDS = 120;
    private static final String KEY_PREFIX = "fenglin:ws:online:";

    private final StringRedisTemplate redis;
    private final String instanceId = UUID.randomUUID().toString().substring(0, 8);
    /** key -> 本实例注册的成员，用于周期刷新 TTL 与下线清理 */
    private final Map<String, Set<String>> localMembers = new ConcurrentHashMap<>();

    public WsSessionRegistry(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void register(long tenantId, long userId, String sessionId) {
        String key = key(tenantId, userId);
        String member = member(sessionId);
        localMembers.computeIfAbsent(key, ignored -> ConcurrentHashMap.newKeySet()).add(member);
        try {
            redis.opsForSet().add(key, member);
            redis.expire(key, Duration.ofSeconds(ONLINE_TTL_SECONDS));
        } catch (RuntimeException ex) {
            log.debug("在线状态写入 Redis 失败，退回本机判断 key={} 原因={}", key, ex.toString());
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
            redis.opsForSet().remove(key, member);
        } catch (RuntimeException ex) {
            log.debug("在线状态清理 Redis 失败 key={} 原因={}", key, ex.toString());
        }
    }

    public boolean isOnline(long tenantId, long userId) {
        try {
            Long size = redis.opsForSet().size(key(tenantId, userId));
            return size != null && size > 0;
        } catch (RuntimeException ex) {
            return hasLocal(tenantId, userId);
        }
    }

    /** 周期刷新本实例在线集合的 TTL，避免长连接因未发心跳被判为离线。 */
    @Scheduled(fixedDelay = 30_000L)
    public void refreshLocalOnlineKeys() {
        localMembers.forEach((key, members) -> {
            if (members.isEmpty()) {
                return;
            }
            try {
                redis.expire(key, Duration.ofSeconds(ONLINE_TTL_SECONDS));
            } catch (RuntimeException ex) {
                log.debug("刷新在线状态 TTL 失败 key={} 原因={}", key, ex.toString());
            }
        });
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
