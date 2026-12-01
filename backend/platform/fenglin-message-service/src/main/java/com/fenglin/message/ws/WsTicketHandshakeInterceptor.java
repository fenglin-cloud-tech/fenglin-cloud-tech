package com.fenglin.message.ws;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * 握手鉴权：只接受携带有效 ticket 的连接，并把校验后的租户/用户写入会话属性。
 * 未携带或校验失败直接 401，不建立 WebSocket 会话。
 */
@Component
public class WsTicketHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_TENANT_ID = "fenglin.ws.tenantId";
    public static final String ATTR_USER_ID = "fenglin.ws.userId";

    private final WsTicketService ticketService;

    public WsTicketHandshakeInterceptor(WsTicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        WsTicketService.Identity identity = ticketService.verify(query(request, "ticket"));
        if (identity == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        attributes.put(ATTR_TENANT_ID, identity.tenantId());
        attributes.put(ATTR_USER_ID, identity.userId());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // 无需处理
    }

    private String query(ServerHttpRequest request, String name) {
        String query = request.getURI().getQuery();
        if (query == null) {
            return null;
        }
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && pair[0].equals(name)) {
                return pair[1];
            }
        }
        return null;
    }
}
