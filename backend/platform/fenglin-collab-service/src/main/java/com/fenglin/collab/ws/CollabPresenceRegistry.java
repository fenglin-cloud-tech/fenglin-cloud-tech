package com.fenglin.collab.ws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 文档在线集合：每个连接作为 Redis 有序集合成员写入，score 为最近一次心跳时间。
 *
 * <p>使用有序集合而非“集合 + key TTL”，是为了让实例崩溃后其成员在 TTL 后自然淘汰：
 * 存活实例只续期自己的成员，不会把崩溃实例的成员一起续期，假在线窗口被限制在
 * {@code ws-online-ttl}（默认 30s，刷新间隔默认 10s）。</p>
 *
 * <p>Redis 不可用时退回本实例内存，文档主链与版本冲突校验不受影响。</p>
 */
@Component
public class CollabPresenceRegistry {

    private static final Logger log = LoggerFactory.getLogger(CollabPresenceRegistry.class);
    private static final String KEY_PREFIX = "fenglin:collab:presence:";

    private final StringRedisTemplate redis;
    private final Duration onlineTtl;
    private final String instanceId = UUID.randomUUID().toString().substring(0, 8);

    /** room -> (member -> userId)，用于本实例成员续期与 Redis 降级读取 */
    private final Map<String, Map<String, Long>> localMembers = new ConcurrentHashMap<>();

    public CollabPresenceRegistry(StringRedisTemplate redis,
                                  @Value("${fenglin.collab.ws-online-ttl:PT30S}") Duration onlineTtl) {
        this.redis = redis;
        this.onlineTtl = onlineTtl;
    }

    public String instanceId() {
        return instanceId;
    }

    public void register(String room, long userId, String sessionId) {
        String member = member(userId, sessionId);
        localMembers.computeIfAbsent(room, ignored -> new ConcurrentHashMap<>()).put(member, userId);
        try {
            String key = key(room);
            redis.opsForZSet().add(key, member, System.currentTimeMillis());
            redis.expire(key, onlineTtl);
        } catch (RuntimeException ex) {
            log.warn("云协在线集合写入 Redis 失败，已退回本实例内存 room={} 原因={}", room, ex.toString());
        }
    }

    public void unregister(String room, long userId, String sessionId) {
        String member = member(userId, sessionId);
        Map<String, Long> members = localMembers.get(room);
        if (members != null) {
            members.remove(member);
            if (members.isEmpty()) {
                localMembers.remove(room, members);
            }
        }
        try {
            String key = key(room);
            Long removed = redis.opsForZSet().remove(key, member);
            if (removed != null && removed > 0) {
                Long remaining = redis.opsForZSet().zCard(key);
                if (remaining != null && remaining == 0) {
                    redis.delete(key);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("云协在线集合移除 Redis 失败，已退回本实例内存 room={} 原因={}", room, ex.toString());
        }
    }

    /** 房间在线用户（同一用户多端/多标签合并为一条，连接数用于展示）。 */
    public List<PresenceMember> members(String room) {
        Map<Long, Integer> counts = new TreeMap<>();
        try {
            String key = key(room);
            pruneExpired(key);
            Set<String> raw = redis.opsForZSet().range(key, 0, -1);
            if (raw != null) {
                raw.forEach(member -> parseUserId(member).ifPresent(userId ->
                        counts.merge(userId, 1, Integer::sum)));
            }
            if (!counts.isEmpty()) {
                return toList(counts);
            }
        } catch (RuntimeException ex) {
            log.warn("云协在线集合读取 Redis 失败，已退回本实例内存 room={} 原因={}", room, ex.toString());
        }
        Map<String, Long> local = localMembers.get(room);
        if (local != null) {
            local.values().forEach(userId -> counts.merge(userId, 1, Integer::sum));
        }
        return toList(counts);
    }

    /**
     * 刷新本实例成员 score 并剪除过期成员，返回“成员数发生变化”的房间，
     * 由调用方补发一次在线列表，避免崩溃实例的幽灵成员长时间留在界面上。
     */
    public Set<String> refreshLocalRooms() {
        Set<String> changed = new HashSet<>();
        long now = System.currentTimeMillis();
        localMembers.forEach((room, members) -> {
            if (members.isEmpty()) {
                return;
            }
            try {
                String key = key(room);
                for (String member : members.keySet()) {
                    redis.opsForZSet().add(key, member, now);
                }
                Long removed = pruneExpired(key);
                redis.expire(key, onlineTtl);
                if (removed != null && removed > 0) {
                    changed.add(room);
                }
            } catch (RuntimeException ex) {
                log.warn("云协在线集合刷新 Redis 失败，已退回本实例内存 room={} 原因={}", room, ex.toString());
            }
        });
        return changed;
    }

    private Long pruneExpired(String key) {
        return redis.opsForZSet().removeRangeByScore(key, Double.NEGATIVE_INFINITY,
                System.currentTimeMillis() - onlineTtl.toMillis());
    }

    private List<PresenceMember> toList(Map<Long, Integer> counts) {
        List<PresenceMember> result = new ArrayList<>(counts.size());
        counts.forEach((userId, connections) -> result.add(new PresenceMember(userId, connections)));
        return result;
    }

    private java.util.Optional<Long> parseUserId(String member) {
        String[] parts = member.split(":", 3);
        if (parts.length != 3) {
            return java.util.Optional.empty();
        }
        try {
            return java.util.Optional.of(Long.parseLong(parts[1]));
        } catch (NumberFormatException ex) {
            return java.util.Optional.empty();
        }
    }

    private String member(long userId, String sessionId) {
        return instanceId + ":" + userId + ":" + sessionId;
    }

    private String key(String room) {
        return KEY_PREFIX + room;
    }

    /** 房间在线成员：用户 ID 与当前连接数。 */
    public record PresenceMember(long userId, int connections) {
    }
}
