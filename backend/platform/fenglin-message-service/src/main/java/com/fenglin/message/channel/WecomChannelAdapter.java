package com.fenglin.message.channel;

import org.springframework.stereotype.Component;

import java.util.List;

/** 企业微信通道骨架：仅校验应用凭证是否齐全，不发起连接。 */
@Component
public class WecomChannelAdapter implements MessageChannelAdapter {

    @Override
    public String channelType() {
        return "WECOM";
    }

    @Override
    public List<String> requiredConfigKeys() {
        return List.of("corp_id", "agent_id", "secret");
    }
}
