package com.fenglin.message.ws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 站内信广播：把推送投递到 Redis 频道，由各实例的订阅者转发给本机连接，
 * 避免会话只存在单实例内存导致多实例部署时消息丢失。
 * Redis 不可用时返回 false，由调用方退回单实例本地推送。
 */
@Component
public class WsMessageBroadcaster {

    public static final String CHANNEL = "fenglin:ws:messages";

    private static final Logger log = LoggerFactory.getLogger(WsMessageBroadcaster.class);

    private final StringRedisTemplate redis;

    public WsMessageBroadcaster(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean publish(long tenantId, long userId, String payload) {
        try {
            redis.convertAndSend(CHANNEL, tenantId + ":" + userId + ":" + payload);
            return true;
        } catch (RuntimeException ex) {
            log.warn("Redis 发布站内信失败，退回本实例推送 tenant={} user={} 原因={}",
                    tenantId, userId, ex.toString());
            return false;
        }
    }
}
