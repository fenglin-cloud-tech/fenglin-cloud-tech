package com.fenglin.collab.ws;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 云协文档房间 WebSocket 入口：路径含文档 ID，握手由票据拦截器完成鉴权。
 */
@Configuration
@EnableWebSocket
public class CollabWebSocketConfig implements WebSocketConfigurer {

    private final CollabPresenceHandler handler;
    private final CollabWsTicketHandshakeInterceptor ticketInterceptor;

    public CollabWebSocketConfig(CollabPresenceHandler handler,
                                 CollabWsTicketHandshakeInterceptor ticketInterceptor) {
        this.handler = handler;
        this.ticketInterceptor = ticketInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/collab/v1/docs/{docId}")
                .addInterceptors(ticketInterceptor)
                .setAllowedOriginPatterns("*");
    }
}
