package com.fenglin.message.channel;

import org.springframework.stereotype.Component;

import java.util.List;

/** 飞书通道骨架：仅校验应用凭证是否齐全，不发起连接。 */
@Component
public class FeishuChannelAdapter implements MessageChannelAdapter {

    @Override
    public String channelType() {
        return "FEISHU";
    }

    @Override
    public List<String> requiredConfigKeys() {
        return List.of("app_id", "app_secret");
    }
}
