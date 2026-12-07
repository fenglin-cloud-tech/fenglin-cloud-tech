package com.fenglin.message.channel;

import java.util.List;

/**
 * 通道配置探测结果。
 *
 * @param configured 必需字段是否齐全
 * @param missing    缺失的字段名
 * @param adapter    适配器名称
 */
public record ChannelProbe(boolean configured, List<String> missing, String adapter) {

    public static ChannelProbe unsupported(String channelType) {
        return new ChannelProbe(false, List.of(), "未适配通道: " + channelType);
    }
}
