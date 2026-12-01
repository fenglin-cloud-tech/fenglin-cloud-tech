package com.fenglin.message.ws;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Redis 订阅启动器：容器由本类自行创建与启动，不交给 Spring 生命周期自动启动，
 * 避免 Redis 暂不可用时整个服务启动失败。
 *
 * <p>后台按固定间隔重试订阅；失败时通过 {@link WsRedisFallback} 打点并记录降级日志，
 * 订阅成功后自动恢复跨实例广播。</p>
 */
@Component
public class WsRedisSubscriptionBootstrap {

    private static final Logger log = LoggerFactory.getLogger(WsRedisSubscriptionBootstrap.class);

    private final RedisMessageListenerContainer container;
    private final WsRedisFallback fallback;
    private volatile boolean subscribed = false;

    public WsRedisSubscriptionBootstrap(RedisConnectionFactory connectionFactory,
                                        WsMessageSubscriber subscriber,
                                        WsRedisFallback fallback) {
        this.container = new RedisMessageListenerContainer();
        this.container.setConnectionFactory(connectionFactory);
        this.container.addMessageListener(subscriber, new ChannelTopic(WsMessageBroadcaster.CHANNEL));
        try {
            // 手动创建容器时需显式初始化，否则 start() 会因 Subscriber 未创建而失败
            this.container.afterPropertiesSet();
        } catch (Exception ex) {
            throw new IllegalStateException("初始化站内信 Redis 订阅容器失败", ex);
        }
        this.fallback = fallback;
    }

    @Scheduled(fixedDelayString = "${fenglin.message.ws-subscribe-retry-ms:5000}")
    public void ensureSubscribed() {
        if (subscribed && container.isRunning()) {
            return;
        }
        try {
            container.start();
            subscribed = true;
            fallback.success();
            log.info("站内信 Redis 订阅已建立，跨实例广播可用");
        } catch (RuntimeException ex) {
            subscribed = false;
            try {
                container.stop();
            } catch (RuntimeException ignored) {
                // 停止失败不影响下一轮重试
            }
            fallback.failure("subscribe", ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        try {
            container.stop();
        } catch (RuntimeException ignored) {
            // 关闭阶段的 Redis 异常无需处理
        }
    }
}
