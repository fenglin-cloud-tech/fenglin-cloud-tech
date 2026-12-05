package com.fenglin.collab.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.collab.service.UserProfileClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 文档房间在线状态：连接建立后广播“谁在看这篇文档”，离开即移除；
 * 在线集合见 {@link CollabPresenceRegistry}，跨实例广播见 {@link CollabPresenceBroadcaster}。
 *
 * <p>身份全部来自 {@link CollabWsTicketHandshakeInterceptor} 校验票据后写入的会话属性，
 * 本类不从客户端消息或 query 读取租户/用户，避免身份伪造与跨租户串房。</p>
 */
@Component
public class CollabPresenceHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(CollabPresenceHandler.class);
    private static final int SEND_TIME_LIMIT_MS = 5000;
    private static final int BUFFER_SIZE_LIMIT = 64 * 1024;
    private static final String TYPE_SNAPSHOT = "presence_snapshot";
    private static final String TYPE_UPDATE = "presence_update";
    private static final String TYPE_PONG = "pong";
    private static final String TYPE_ERROR = "error";

    /** room = tenantId:docId，value = sessionId -> 受并发保护的会话 */
    private final Map<String, Map<String, WebSocketSession>> sessions = new ConcurrentHashMap<>();

    private final CollabPresenceRegistry registry;
    private final CollabPresenceBroadcaster broadcaster;
    private final UserProfileClient userProfileClient;
    private final ObjectMapper objectMapper;

    public CollabPresenceHandler(CollabPresenceRegistry registry,
                                 CollabPresenceBroadcaster broadcaster,
                                 UserProfileClient userProfileClient,
                                 ObjectMapper objectMapper) {
        this.registry = registry;
        this.broadcaster = broadcaster;
        this.userProfileClient = userProfileClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        SessionIdentity identity = identity(session);
        if (identity == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("缺少握手身份"));
            return;
        }
        WebSocketSession guarded = new ConcurrentWebSocketSessionDecorator(
                session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
        sessions.computeIfAbsent(identity.room(), ignored -> new ConcurrentHashMap<>())
                .put(session.getId(), guarded);
        registry.register(identity.room(), identity.userId(), session.getId());
        send(guarded, payload(TYPE_SNAPSHOT, identity.room(), identity.userId()));
        broadcastPresence(identity.room());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        SessionIdentity identity = identity(session);
        if (identity == null) {
            return;
        }
        String text = message.getPayload() == null ? "" : message.getPayload().trim();
        if ("ping".equalsIgnoreCase(text)) {
            sendTo(identity.room(), session, simple(TYPE_PONG));
            return;
        }
        try {
            JsonNode node = objectMapper.readTree(text);
            String type = node == null ? null : node.path("type").asText(null);
            if ("ping".equals(type)) {
                sendTo(identity.room(), session, simple(TYPE_PONG));
            } else if ("presence_sync".equals(type)) {
                sendTo(identity.room(), session, payload(TYPE_SNAPSHOT, identity.room(), identity.userId()));
            } else {
                sendTo(identity.room(), session, error("2000001", "不支持的消息类型"));
            }
        } catch (Exception ex) {
            sendTo(identity.room(), session, error("2000001", "消息体必须是合法 JSON"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        SessionIdentity identity = identity(session);
        if (identity == null) {
            return;
        }
        Map<String, WebSocketSession> roomSessions = sessions.get(identity.room());
        if (roomSessions != null) {
            roomSessions.remove(session.getId());
            if (roomSessions.isEmpty()) {
                sessions.remove(identity.room(), roomSessions);
            }
        }
        registry.unregister(identity.room(), identity.userId(), session.getId());
        broadcastPresence(identity.room());
    }

    /**
     * 周期刷新在线集合，并在剪除崩溃实例残留成员后补发一次在线列表。
     */
    @Scheduled(fixedDelayString = "${fenglin.collab.ws-online-refresh-ms:10000}")
    public void refreshPresence() {
        Set<String> changedRooms = registry.refreshLocalRooms();
        changedRooms.forEach(this::broadcastPresence);
    }

    /** 仅供 Redis 订阅者调用：把其它实例的在线列表推给本机同房间连接。 */
    public void pushLocal(String room, String payload) {
        Map<String, WebSocketSession> roomSessions = sessions.get(room);
        if (roomSessions == null || roomSessions.isEmpty()) {
            return;
        }
        roomSessions.forEach((sessionId, session) -> {
            if (!session.isOpen()) {
                roomSessions.remove(sessionId);
                return;
            }
            send(session, payload);
        });
    }

    public boolean isSelfOrigin(String origin) {
        return registry.instanceId().equals(origin);
    }

    private void broadcastPresence(String room) {
        String payload = payload(TYPE_UPDATE, room, null);
        // 先保证本机连接收到，再广播其它实例；订阅端会跳过本实例来源，避免重复推送。
        pushLocal(room, payload);
        broadcaster.publish(room, payload, registry.instanceId());
    }

    private String payload(String type, String room, Long selfUserId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", type);
        body.put("doc_id", docIdOf(room));
        List<CollabPresenceRegistry.PresenceMember> presenceMembers = registry.members(room);
        Map<Long, UserProfileClient.Profile> profiles = userProfileClient.profiles(tenantIdOf(room),
                presenceMembers.stream().map(CollabPresenceRegistry.PresenceMember::userId).toList());
        List<Map<String, Object>> members = new ArrayList<>();
        for (CollabPresenceRegistry.PresenceMember member : presenceMembers) {
            Map<String, Object> item = new LinkedHashMap<>();
            // 用户 ID 以字符串下发，避免前端 Number 精度丢失
            item.put("user_id", String.valueOf(member.userId()));
            item.put("connections", member.connections());
            UserProfileClient.Profile profile = profiles.get(member.userId());
            if (profile != null) {
                item.put("display_name", profile.displayName());
                if (profile.avatarUrl() != null && !profile.avatarUrl().isBlank()) {
                    item.put("avatar_url", profile.avatarUrl());
                }
            }
            members.add(item);
        }
        body.put("members", members);
        body.put("online_count", members.size());
        if (selfUserId != null) {
            body.put("self_user_id", String.valueOf(selfUserId));
        }
        body.put("server_time", Instant.now().toString());
        return write(body);
    }

    private String simple(String type) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", type);
        return write(body);
    }

    private String error(String code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", TYPE_ERROR);
        body.put("code", code);
        body.put("message", message);
        return write(body);
    }

    private String write(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception ex) {
            return "{\"type\":\"error\",\"code\":\"2000001\",\"message\":\"序列化失败\"}";
        }
    }

    private void sendTo(String room, WebSocketSession fallback, String payload) {
        Map<String, WebSocketSession> roomSessions = sessions.get(room);
        WebSocketSession target = roomSessions == null ? null : roomSessions.get(fallback.getId());
        send(target == null ? fallback : target, payload);
    }

    private void send(WebSocketSession session, String payload) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(payload));
        } catch (Exception ex) {
            log.debug("云协在线状态推送失败 session={} 原因={}", session.getId(), ex.toString());
        }
    }

    private SessionIdentity identity(WebSocketSession session) {
        Object tenant = session.getAttributes().get(CollabWsTicketHandshakeInterceptor.ATTR_TENANT_ID);
        Object user = session.getAttributes().get(CollabWsTicketHandshakeInterceptor.ATTR_USER_ID);
        Object docId = session.getAttributes().get(CollabWsTicketHandshakeInterceptor.ATTR_DOC_ID);
        if (!(tenant instanceof Number tenantId) || !(user instanceof Number userId)
                || !(docId instanceof String doc)) {
            return null;
        }
        return new SessionIdentity(tenantId.longValue(), userId.longValue(), doc);
    }

    private String docIdOf(String room) {
        int idx = room.indexOf(':');
        return idx < 0 ? room : room.substring(idx + 1);
    }

    private long tenantIdOf(String room) {
        int idx = room.indexOf(':');
        if (idx <= 0) {
            return 0L;
        }
        try {
            return Long.parseLong(room.substring(0, idx));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private record SessionIdentity(long tenantId, long userId, String docId) {
        String room() {
            return tenantId + ":" + docId;
        }
    }
}
