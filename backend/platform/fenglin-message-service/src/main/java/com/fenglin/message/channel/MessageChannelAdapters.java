package com.fenglin.message.channel;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通道适配器注册表：负责解析通道配置并给出缺失凭证字段。
 */
@Component
public class MessageChannelAdapters {

    private final Map<String, MessageChannelAdapter> adapters = new LinkedHashMap<>();
    private final ObjectMapper objectMapper;

    public MessageChannelAdapters(List<MessageChannelAdapter> adapters, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        adapters.forEach(adapter -> this.adapters.put(adapter.channelType(), adapter));
    }

    public boolean supports(String channelType) {
        return adapters.containsKey(channelType);
    }

    public ChannelProbe probe(String channelType, String configJson) {
        MessageChannelAdapter adapter = adapters.get(channelType);
        if (adapter == null) {
            return ChannelProbe.unsupported(channelType);
        }
        Map<String, Object> config = parse(configJson);
        List<String> missing = new ArrayList<>();
        for (String key : adapter.requiredConfigKeys()) {
            Object value = config.get(key);
            if (value == null || String.valueOf(value).isBlank()) {
                missing.add(key);
            }
        }
        return new ChannelProbe(missing.isEmpty(), missing, channelType);
    }

    private Map<String, Object> parse(String configJson) {
        if (configJson == null || configJson.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(configJson, new TypeReference<>() {
            });
            return parsed == null ? Map.of() : parsed;
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
