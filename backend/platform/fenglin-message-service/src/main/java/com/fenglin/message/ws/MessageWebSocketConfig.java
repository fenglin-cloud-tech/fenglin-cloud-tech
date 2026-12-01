package com.fenglin.message.ws;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class MessageWebSocketConfig implements WebSocketConfigurer {

    private final MessageWebSocketHandler handler;
    private final WsTicketHandshakeInterceptor ticketInterceptor;

    public MessageWebSocketConfig(MessageWebSocketHandler handler,
                                  WsTicketHandshakeInterceptor ticketInterceptor) {
        this.handler = handler;
        this.ticketInterceptor = ticketInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/messages")
                .addInterceptors(ticketInterceptor)
                .setAllowedOriginPatterns("*");
    }
}
