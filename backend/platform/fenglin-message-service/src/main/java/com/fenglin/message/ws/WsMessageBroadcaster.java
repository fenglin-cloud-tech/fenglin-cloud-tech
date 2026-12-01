package com.fenglin.message.ws;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 站内信广播：把推送投递到 Redis 频道，由各实例的订阅者转发给本机连接，
 * 避免会话只存在单实例内存导致多实例部署时消息丢失。
 * Redis 不可用时返回 false，由调用方退回单实例本地推送，并通过 {@link WsRedisFallback} 标记降级。
 */
@Component
public class WsMessageBroadcaster {

    public static final String CHANNEL = "fenglin:ws:messages";

    private final StringRedisTemplate redis;
    private final WsRedisFallback fallback;

    public WsMessageBroadcaster(StringRedisTemplate redis, WsRedisFallback fallback) {
        this.redis = redis;
        this.fallback = fallback;
    }

    public boolean publish(long tenantId, long userId, String payload) {
        try {
            redis.convertAndSend(CHANNEL, tenantId + ":" + userId + ":" + payload);
            fallback.success();
            return true;
        } catch (RuntimeException ex) {
            fallback.failure("publish", ex);
            return false;
        }
    }
}
