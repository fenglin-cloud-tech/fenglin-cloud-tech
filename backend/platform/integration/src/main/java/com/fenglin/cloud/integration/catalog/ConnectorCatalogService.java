package com.fenglin.cloud.integration.catalog;

import java.util.List;

import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.integration.catalog.CatalogDtos.CatalogDetail;
import com.fenglin.cloud.integration.catalog.CatalogDtos.CatalogItem;
import com.fenglin.cloud.integration.support.Pages;
import com.fenglin.cloud.integration.support.Pages.PageInfo;
import com.fenglin.cloud.integration.support.Pages.Paged;

/**
 * 目录查询：15 个首发连接器（设计 02 §3.3），支持域/协议/方向过滤。
 */
@Service
public class ConnectorCatalogService {

    private final ConnectorCatalogRepository repository;

    public ConnectorCatalogService(ConnectorCatalogRepository repository) {
        this.repository = repository;
    }

    public Paged<CatalogItem> list(String domain, String protocol, String direction,
                                   int page, int size) {
        List<CatalogItem> items = repository
                .search(domain, protocol, direction, Pages.offset(page, size), size)
                .stream().map(CatalogDtos::item).toList();
        return new Paged<>(items,
                new PageInfo(page, size, repository.count(domain, protocol, direction)));
    }

    /**
     * 处理明细，入参依次为连接器编码。
     *
     * @param connectorCode 连接器编码
     *
     * @return 明细
     */
    public CatalogDetail detail(String connectorCode) {
        return repository.find(connectorCode).map(CatalogDtos::detail)
                .orElseThrow(() -> ApiException.notFound("连接器不存在：" + connectorCode));
    }
}
