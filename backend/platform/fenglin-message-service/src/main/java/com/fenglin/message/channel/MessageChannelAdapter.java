package com.fenglin.message.channel;

import java.util.List;

/**
 * 外部消息通道适配器骨架。
 *
 * <p>当前版本仅负责声明通道所需的凭证字段并做配置完备性探测；
 * 不连接任何第三方服务，也不会伪造发送成功。真正投递需在后续版本接入。</p>
 */
public interface MessageChannelAdapter {

    String channelType();

    /**
     * 建立该通道所需的配置字段（JSON key）。
     */
    List<String> requiredConfigKeys();
}
