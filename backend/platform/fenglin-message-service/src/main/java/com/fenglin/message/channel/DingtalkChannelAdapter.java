package com.fenglin.message.channel;

import org.springframework.stereotype.Component;

import java.util.List;

/** 钉钉通道骨架：仅校验应用凭证是否齐全，不发起连接。 */
@Component
public class DingtalkChannelAdapter implements MessageChannelAdapter {

    @Override
    public String channelType() {
        return "DINGTALK";
    }

    @Override
    public List<String> requiredConfigKeys() {
        return List.of("app_key", "app_secret", "agent_id");
    }
}
