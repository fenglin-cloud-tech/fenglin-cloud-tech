package com.fenglin.cloud.integration.catalog;

import java.util.List;

import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorObject;

/**
 * 连接器目录 API DTO（contracts/connector.openapi.yaml CatalogItem / CatalogDetail）。
 */
public final class CatalogDtos {

    private CatalogDtos() {
    }

    /**
     * 目录项目记录，作为集成平台域内部传递的数据载体。
     */
    public record CatalogItem(String connectorCode, String name, String vendor, String domain,
                              String protocol, String direction, List<String> authTypes,
                              int objectCount, boolean certified, String version) {
    }

    /**
     * 目录明细记录，作为集成平台域内部传递的数据载体。
     */
    public record CatalogDetail(String connectorCode, String name, String vendor, String domain,
                                String protocol, String direction, List<String> authTypes,
                                int objectCount, boolean certified, String version,
                                String description, String status,
                                List<ConnectorObject> objects) {
    }

    /**
     * 处理项目，入参依次为definition 入参。
     *
     * @param definition definition 入参
     *
     * @return 项目
     */
    public static CatalogItem item(ConnectorDefinition definition) {
        return new CatalogItem(definition.connectorCode(), definition.name(),
                definition.vendor(), definition.domain(), definition.protocol(),
                definition.direction(), definition.authTypes(), definition.objects().size(),
                definition.certified(), definition.version());
    }

    /**
     * 处理明细，入参依次为definition 入参。
     *
     * @param definition definition 入参
     *
     * @return 明细
     */
    public static CatalogDetail detail(ConnectorDefinition definition) {
        return new CatalogDetail(definition.connectorCode(), definition.name(),
                definition.vendor(), definition.domain(), definition.protocol(),
                definition.direction(), definition.authTypes(), definition.objects().size(),
                definition.certified(), definition.version(), definition.description(),
                definition.status(), definition.objects());
    }
}
