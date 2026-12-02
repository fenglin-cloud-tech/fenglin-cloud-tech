package com.fenglin.collab.ws;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Redis 订阅启动器：自行创建并启动订阅容器，Redis 暂不可用时不阻塞服务启动，
 * 后台按固定间隔重试，恢复后自动重新获得跨实例在线状态广播能力。
 */
@Component
public class CollabWsSubscriptionBootstrap {

    private static final Logger log = LoggerFactory.getLogger(CollabWsSubscriptionBootstrap.class);

    private final RedisMessageListenerContainer container;
    private volatile boolean subscribed = false;

    public CollabWsSubscriptionBootstrap(RedisConnectionFactory connectionFactory,
                                         CollabPresenceSubscriber subscriber) {
        this.container = new RedisMessageListenerContainer();
        this.container.setConnectionFactory(connectionFactory);
        this.container.addMessageListener(subscriber, new ChannelTopic(CollabPresenceBroadcaster.CHANNEL));
        try {
            this.container.afterPropertiesSet();
        } catch (Exception ex) {
            throw new IllegalStateException("初始化云协在线状态 Redis 订阅容器失败", ex);
        }
    }

    @Scheduled(fixedDelayString = "${fenglin.collab.ws-subscribe-retry-ms:5000}")
    public void ensureSubscribed() {
        if (subscribed && container.isRunning()) {
            return;
        }
        try {
            container.start();
            subscribed = true;
            log.info("云协文档在线状态 Redis 订阅已建立，跨实例广播可用");
        } catch (RuntimeException ex) {
            subscribed = false;
            try {
                container.stop();
            } catch (RuntimeException ignored) {
                // 停止失败不影响下一轮重试
            }
            log.warn("云协文档在线状态 Redis 订阅失败，稍后重试：{}", ex.toString());
        }
    }

    @PreDestroy
    public void shutdown() {
        try {
            container.stop();
        } catch (RuntimeException ignored) {
            // 关闭阶段异常无需处理
        }
    }
}
