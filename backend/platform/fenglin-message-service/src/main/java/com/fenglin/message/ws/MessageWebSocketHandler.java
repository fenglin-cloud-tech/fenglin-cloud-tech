package com.fenglin.message.ws;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 站内信实时推送：连接身份由 {@link WsTicketHandshakeInterceptor} 校验票据后写入会话属性，
 * 本类不再从 query 参数读取 tenant_id/user_id，避免客户端裸传身份。
 * 同一用户允许多端/多标签页同时在线。
 *
 * <p>会话只存在本实例内存，广播经 Redis 发布订阅转发到所有实例；Redis 不可用时退回本实例推送，
 * 在线判断同样优先走 Redis，失败时退回本机连接。</p>
 */
@Component
public class MessageWebSocketHandler extends TextWebSocketHandler {

    private static final int SEND_TIME_LIMIT_MS = 5000;
    private static final int BUFFER_SIZE_LIMIT = 64 * 1024;

    /** key = tenantId:userId，value = sessionId -> session */
    private final Map<String, Map<String, WebSocketSession>> sessions = new ConcurrentHashMap<>();

    private final WsMessageBroadcaster broadcaster;
    private final WsSessionRegistry registry;

    public MessageWebSocketHandler(WsMessageBroadcaster broadcaster, WsSessionRegistry registry) {
        this.broadcaster = broadcaster;
        this.registry = registry;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Object tenant = session.getAttributes().get(WsTicketHandshakeInterceptor.ATTR_TENANT_ID);
        Object user = session.getAttributes().get(WsTicketHandshakeInterceptor.ATTR_USER_ID);
        if (!(tenant instanceof Number tenantId) || !(user instanceof Number userId)) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("缺少握手身份"));
            return;
        }
        WebSocketSession guarded = new ConcurrentWebSocketSessionDecorator(
                session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
        sessions.computeIfAbsent(key(tenantId.longValue(), userId.longValue()), ignored -> new ConcurrentHashMap<>())
                .put(session.getId(), guarded);
        registry.register(tenantId.longValue(), userId.longValue(), session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        // 心跳：客户端定时发 ping，服务端回 pong，便于连接保活与前端判断链路存活
        if ("ping".equalsIgnoreCase(message.getPayload().trim())) {
            session.sendMessage(new TextMessage("pong"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object tenant = session.getAttributes().get(WsTicketHandshakeInterceptor.ATTR_TENANT_ID);
        Object user = session.getAttributes().get(WsTicketHandshakeInterceptor.ATTR_USER_ID);
        if (tenant instanceof Number tenantId && user instanceof Number userId) {
            registry.unregister(tenantId.longValue(), userId.longValue(), session.getId());
        }
        sessions.forEach((key, userSessions) -> {
            userSessions.remove(session.getId());
            if (userSessions.isEmpty()) {
                sessions.remove(key, userSessions);
            }
        });
    }

    public boolean isOnline(long tenantId, long userId) {
        return registry.isOnline(tenantId, userId);
    }

    /**
     * 推送给某用户的全部在线会话：先经 Redis 广播（各实例订阅后推本机连接）；
     * Redis 不可用时退回本实例推送。返回用户是否在线。
     */
    public boolean push(long tenantId, long userId, String payload) {
        if (!isOnline(tenantId, userId)) {
            return false;
        }
        if (!broadcaster.publish(tenantId, userId, payload)) {
            pushLocal(tenantId, userId, payload);
        }
        return true;
    }

    /** 仅供 Redis 订阅者调用：推送本实例持有的该用户会话。 */
    public void pushLocal(long tenantId, long userId, String payload) {
        Map<String, WebSocketSession> userSessions = sessions.get(key(tenantId, userId));
        if (userSessions == null || userSessions.isEmpty()) {
            return;
        }
        for (Map.Entry<String, WebSocketSession> entry : userSessions.entrySet()) {
            WebSocketSession session = entry.getValue();
            if (!session.isOpen()) {
                userSessions.remove(entry.getKey());
                continue;
            }
            try {
                session.sendMessage(new TextMessage(payload));
            } catch (Exception e) {
                userSessions.remove(entry.getKey());
            }
        }
    }

    private String key(long tenantId, long userId) {
        return tenantId + ":" + userId;
    }
}
