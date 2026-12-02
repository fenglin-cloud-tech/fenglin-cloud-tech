package com.fenglin.collab.ws;

import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 订阅云协在线状态频道，把其它实例发布的在线列表转给本机对应文档房间。
 * 来源实例与自己相同的消息直接跳过，避免本机重复推送。
 */
@Component
public class CollabPresenceSubscriber implements MessageListener {

    private final CollabPresenceHandler handler;

    public CollabPresenceSubscriber(CollabPresenceHandler handler) {
        this.handler = handler;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        String[] parts = body.split("\\|", 3);
        if (parts.length != 3) {
            return;
        }
        String room = parts[0];
        String origin = parts[1];
        String payload = parts[2];
        if (handler.isSelfOrigin(origin)) {
            return;
        }
        handler.pushLocal(room, payload);
    }
}
