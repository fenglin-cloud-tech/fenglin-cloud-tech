package com.fenglin.collab.ws;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 文档在线状态广播：投递到 Redis 频道，由各实例订阅后转发给本机连接。
 * 消息格式 {@code tenantId|docId|originInstance|payload}，用竖线分隔避免与 JSON 内的冒号冲突。
 */
@Component
public class CollabPresenceBroadcaster {

    public static final String CHANNEL = "fenglin:collab:presence";

    private final StringRedisTemplate redis;

    public CollabPresenceBroadcaster(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean publish(String room, String payload, String originInstance) {
        try {
            redis.convertAndSend(CHANNEL, room + "|" + originInstance + "|" + payload);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
