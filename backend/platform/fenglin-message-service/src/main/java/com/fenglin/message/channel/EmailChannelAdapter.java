package com.fenglin.message.channel;

import org.springframework.stereotype.Component;

import java.util.List;

/** 邮件通道骨架：仅校验 SMTP 凭证是否齐全，不发起连接。 */
@Component
public class EmailChannelAdapter implements MessageChannelAdapter {

    @Override
    public String channelType() {
        return "EMAIL";
    }

    @Override
    public List<String> requiredConfigKeys() {
        return List.of("host", "port", "username", "password", "from");
    }
}
