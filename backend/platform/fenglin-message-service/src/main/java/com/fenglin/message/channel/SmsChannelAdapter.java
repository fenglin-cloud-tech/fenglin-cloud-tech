package com.fenglin.message.channel;

import org.springframework.stereotype.Component;

import java.util.List;

/** 短信通道骨架：仅校验供应商凭证是否齐全，不发起连接。 */
@Component
public class SmsChannelAdapter implements MessageChannelAdapter {

    @Override
    public String channelType() {
        return "SMS";
    }

    @Override
    public List<String> requiredConfigKeys() {
        return List.of("provider", "access_key_id", "access_key_secret", "sign_name");
    }
}
