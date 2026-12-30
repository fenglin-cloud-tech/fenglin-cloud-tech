package com.fenglin.cloud.integration.adapter;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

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

    /**
     * 查询相关数据，入参依次为protocol 入参。
     *
     * @param protocol protocol 入参
     *
     * @return 相关数据
     */
    public Optional<ConnectorAdapter> find(String protocol) {
        return adapters.stream().filter(adapter -> adapter.supports(protocol)).findFirst();
    }

    /**
     * 处理相关数据，入参依次为protocol 入参。
     *
     * @param protocol protocol 入参
     *
     * @return 相关数据
     */
    public ConnectorAdapter require(String protocol) {
        return find(protocol).orElseThrow(() -> new AdapterException(
                AdapterException.FailureType.PERMANENT, "协议适配器未启用：" + protocol));
    }
}
