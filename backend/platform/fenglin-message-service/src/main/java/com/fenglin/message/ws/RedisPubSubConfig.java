package com.fenglin.message.ws;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * 站内信跨实例广播的订阅容器：每个实例都订阅同一频道，收到后只推给本机连接。
 */
@Configuration
public class RedisPubSubConfig {

    @Bean
    public RedisMessageListenerContainer wsMessageListenerContainer(RedisConnectionFactory connectionFactory,
                                                                   WsMessageSubscriber subscriber) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(subscriber, new ChannelTopic(WsMessageBroadcaster.CHANNEL));
        return container;
    }
}
