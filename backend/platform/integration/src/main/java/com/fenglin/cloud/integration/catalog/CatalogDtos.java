package com.fenglin.cloud.integration.catalog;

import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorDefinition;
import com.fenglin.cloud.integration.catalog.CatalogModels.ConnectorObject;

import java.util.List;

/**
 * 连接器目录 API DTO（contracts/connector.openapi.yaml CatalogItem / CatalogDetail）。
 */
public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CatalogItem(String connectorCode, String name, String vendor, String domain,
                              String protocol, String direction, List<String> authTypes,
                              int objectCount, boolean certified, String version) {
    }

    public record CatalogDetail(String connectorCode, String name, String vendor, String domain,
                                String protocol, String direction, List<String> authTypes,
                                int objectCount, boolean certified, String version,
                                String description, String status,
                                List<ConnectorObject> objects) {
    }

    public static CatalogItem item(ConnectorDefinition definition) {
        return new CatalogItem(definition.connectorCode(), definition.name(),
                definition.vendor(), definition.domain(), definition.protocol(),
                definition.direction(), definition.authTypes(), definition.objects().size(),
                definition.certified(), definition.version());
    }

    public static CatalogDetail detail(ConnectorDefinition definition) {
        return new CatalogDetail(definition.connectorCode(), definition.name(),
                definition.vendor(), definition.domain(), definition.protocol(),
                definition.direction(), definition.authTypes(), definition.objects().size(),
                definition.certified(), definition.version(), definition.description(),
                definition.status(), definition.objects());
    }
}
