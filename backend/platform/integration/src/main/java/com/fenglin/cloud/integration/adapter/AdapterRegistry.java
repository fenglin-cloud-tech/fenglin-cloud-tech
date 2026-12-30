package com.fenglin.cloud.integration.adapter;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * 协议 → 适配器注册表。新增协议只需新增 ConnectorAdapter 实现，
 * 不为单个客户新增分支（设计 02 §3.3）。
 */
@Component
public class AdapterRegistry {

    private final List<ConnectorAdapter> adapters;

    public AdapterRegistry(List<ConnectorAdapter> adapters) {
        this.adapters = adapters;
    }

    public Optional<ConnectorAdapter> find(String protocol) {
        return adapters.stream().filter(adapter -> adapter.supports(protocol)).findFirst();
    }

    public ConnectorAdapter require(String protocol) {
        return find(protocol).orElseThrow(() -> new AdapterException(
                AdapterException.FailureType.PERMANENT, "协议适配器未启用：" + protocol));
    }
}
