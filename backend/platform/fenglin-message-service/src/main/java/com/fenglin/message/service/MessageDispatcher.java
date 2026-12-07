package com.fenglin.message.service;

import com.fenglin.message.channel.ChannelProbe;
import com.fenglin.message.channel.MessageChannelAdapters;
import com.fenglin.message.mapper.MessageChannelMapper;
import com.fenglin.message.ws.MessageWebSocketHandler;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 通道适配：站内信与 WS 为内置投递；邮件/短信/企微/飞书/钉钉只做凭证探测，
 * 缺凭证返回 NOT_CONFIGURED，凭证齐全也只返回 NOT_IMPLEMENTED，绝不伪造发送成功。
 */
@Component
public class MessageDispatcher {

    public static final String NOT_CONFIGURED = "NOT_CONFIGURED";
    public static final String NOT_IMPLEMENTED = "NOT_IMPLEMENTED";

    private final MessageWebSocketHandler webSocketHandler;
    private final MessageChannelMapper channelMapper;
    private final MessageChannelAdapters adapters;

    public MessageDispatcher(MessageWebSocketHandler webSocketHandler, MessageChannelMapper channelMapper,
                             MessageChannelAdapters adapters) {
        this.webSocketHandler = webSocketHandler;
        this.channelMapper = channelMapper;
        this.adapters = adapters;
    }

    public DispatchResult dispatch(long tenantId, long receiverId, String channel,
                                   long messageId, String title, String content) {
        return switch (channel) {
            case "STATION" -> {
                // 站内信落库即视为成功；若用户在线，顺带实时推一份，推送失败不影响站内信状态
                webSocketHandler.push(tenantId, receiverId, payload(messageId, title, content));
                yield new DispatchResult("SENT", "DELIVERED", null);
            }
            case "WS" -> {
                if (webSocketHandler.push(tenantId, receiverId, payload(messageId, title, content))) {
                    yield new DispatchResult("SENT", "DELIVERED", null);
                }
                yield new DispatchResult("FAILED", "FAILED", "WS 会话离线");
            }
            default -> dispatchExternal(tenantId, channel);
        };
    }

    private DispatchResult dispatchExternal(long tenantId, String channel) {
        if (!adapters.supports(channel)) {
            return new DispatchResult("FAILED", NOT_CONFIGURED,
                    NOT_CONFIGURED + ": 未适配通道 " + channel);
        }
        Map<String, Object> config = channelMapper.findEnabled(tenantId, channel);
        if (config == null) {
            return new DispatchResult("FAILED", NOT_CONFIGURED,
                    NOT_CONFIGURED + ": 租户未配置启用的 " + channel + " 通道");
        }
        ChannelProbe probe = adapters.probe(channel, (String) config.get("config"));
        if (!probe.configured()) {
            return new DispatchResult("FAILED", NOT_CONFIGURED,
                    NOT_CONFIGURED + ": " + channel + " 通道缺少凭证字段 " + String.join(", ", probe.missing()));
        }
        return new DispatchResult("FAILED", NOT_IMPLEMENTED,
                NOT_IMPLEMENTED + ": " + channel + " 适配器骨架已就绪，尚未接入第三方投递");
    }

    private String payload(long messageId, String title, String content) {
        return "{\"type\":\"MESSAGE\",\"message_id\":" + messageId + ",\"title\":"
                + quote(title) + ",\"content\":" + quote(content) + "}";
    }

    private String quote(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    public record DispatchResult(String messageStatus, String receiptStatus, String error) {
    }
}
