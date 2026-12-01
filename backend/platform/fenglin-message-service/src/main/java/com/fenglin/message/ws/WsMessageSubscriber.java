package com.fenglin.message.ws;

import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 订阅站内信广播频道，把消息转给本实例上的 WebSocket 会话。
 * 频道消息格式：{@code tenantId:userId:payload}，payload 为 JSON，用 limit=3 保留其内部冒号。
 */
@Component
public class WsMessageSubscriber implements MessageListener {

    private final MessageWebSocketHandler handler;

    public WsMessageSubscriber(MessageWebSocketHandler handler) {
        this.handler = handler;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        String[] parts = body.split(":", 3);
        if (parts.length != 3) {
            return;
        }
        try {
            handler.pushLocal(Long.parseLong(parts[0]), Long.parseLong(parts[1]), parts[2]);
        } catch (NumberFormatException ignored) {
            // 非法消息直接丢弃，不影响其它订阅者
        }
    }
}
